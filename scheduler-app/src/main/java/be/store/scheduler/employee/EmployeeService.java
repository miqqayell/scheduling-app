package be.store.scheduler.employee;

import be.store.scheduler.audit.AuditAction;
import be.store.scheduler.audit.AuditService;
import be.store.scheduler.audit.AuditService.Target;
import be.store.scheduler.auth.SessionInvalidator;
import be.store.scheduler.auth.TokenService;
import be.store.scheduler.common.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;

@Service
public class EmployeeService {

    private final EmployeeRepository employees;
    private final TokenService tokens;
    private final SessionInvalidator sessions;
    private final AuditService audit;
    private final Clock clock;

    public EmployeeService(EmployeeRepository employees, TokenService tokens, SessionInvalidator sessions,
                           AuditService audit, Clock clock) {
        this.employees = employees;
        this.tokens = tokens;
        this.sessions = sessions;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public boolean hasAcceptedPrivacyNotice(Long employeeId) {
        return find(employeeId).getPrivacyAcceptedAt() != null;
    }

    @Transactional
    public void acceptPrivacyNotice(Long employeeId) {
        Employee employee = find(employeeId);
        if (employee.getPrivacyAcceptedAt() == null) {
            employee.acceptPrivacyNotice(Instant.now(clock));
            audit.record(AuditAction.PRIVACY_NOTICE_ACCEPTED, Target.of(employee), null, null);
        }
    }

    @Transactional
    public void deactivate(Long employeeId) {
        Employee employee = find(employeeId);
        if (!employee.isActive()) {
            return;
        }
        employee.deactivate(Instant.now(clock));
        tokens.revokeAll(employee);
        sessions.expireAllSessions(employee.getId());
        audit.record(AuditAction.EMPLOYEE_DEACTIVATED, Target.of(employee),
                Map.of("active", true), Map.of("active", false));
    }

    private Employee find(Long employeeId) {
        return employees.findById(employeeId)
                .orElseThrow(() -> new NotFoundException("Employee " + employeeId + " not found"));
    }
}
