package be.store.scheduler.auth;

import be.store.scheduler.audit.AuditAction;
import be.store.scheduler.audit.AuditService;
import be.store.scheduler.audit.AuditService.Target;
import be.store.scheduler.employee.Employee;
import be.store.scheduler.employee.EmployeeRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class PasswordResetService {

    private final EmployeeRepository employees;
    private final TokenService tokens;
    private final AuthMails mails;
    private final AuditService audit;
    private final PasswordEncoder passwordEncoder;
    private final SessionInvalidator sessions;

    public PasswordResetService(EmployeeRepository employees, TokenService tokens, AuthMails mails, AuditService audit,
                                PasswordEncoder passwordEncoder, SessionInvalidator sessions) {
        this.employees = employees;
        this.tokens = tokens;
        this.mails = mails;
        this.audit = audit;
        this.passwordEncoder = passwordEncoder;
        this.sessions = sessions;
    }

    @Transactional
    public void requestReset(String email) {
        Optional<Employee> found = employees.findByEmailIgnoreCase(Employee.normalizeEmail(email))
                .filter(Employee::isActive);
        if (found.isEmpty()) {
            return;
        }
        Employee employee = found.get();
        if (employee.isInvitePending()) {
            mails.sendInvite(employee, tokens.issue(employee, TokenType.INVITE));
            audit.recordAs(employee, AuditAction.INVITE_RESENT, Target.of(employee), null, null);
            return;
        }
        mails.sendPasswordReset(employee, tokens.issue(employee, TokenType.PASSWORD_RESET));
        audit.recordAs(employee, AuditAction.PASSWORD_RESET_REQUESTED, Target.of(employee), null, null);
    }

    @Transactional
    public void sendLinkOnBehalfOf(Employee employee) {
        if (!employee.isActive()) {
            return;
        }
        if (employee.isInvitePending()) {
            mails.sendInvite(employee, tokens.issue(employee, TokenType.INVITE));
            audit.record(AuditAction.INVITE_RESENT, Target.of(employee), null, null);
            return;
        }
        mails.sendPasswordReset(employee, tokens.issue(employee, TokenType.PASSWORD_RESET));
        audit.record(AuditAction.PASSWORD_RESET_REQUESTED, Target.of(employee), null, null);
    }

    @Transactional(readOnly = true)
    public boolean isUsable(String rawToken) {
        return tokens.findUsable(rawToken, TokenType.PASSWORD_RESET).isPresent();
    }

    @Transactional
    public Employee reset(String rawToken, String newPassword) {
        AuthToken token = tokens.findUsable(rawToken, TokenType.PASSWORD_RESET)
                .orElseThrow(InvalidTokenException::new);
        Employee employee = token.getEmployee();
        employee.setPassword(passwordEncoder.encode(newPassword));
        tokens.markUsed(token);
        sessions.expireAllSessions(employee.getId());
        audit.recordAs(employee, AuditAction.PASSWORD_RESET, Target.of(employee), null, null);
        return employee;
    }
}
