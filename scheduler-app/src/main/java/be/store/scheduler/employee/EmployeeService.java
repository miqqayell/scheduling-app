package be.store.scheduler.employee;

import be.store.scheduler.audit.AuditAction;
import be.store.scheduler.audit.AuditService;
import be.store.scheduler.audit.AuditService.Target;
import be.store.scheduler.auth.InviteService;
import be.store.scheduler.auth.PasswordResetService;
import be.store.scheduler.auth.SessionInvalidator;
import be.store.scheduler.auth.TokenService;
import be.store.scheduler.common.BusinessRuleException;
import be.store.scheduler.common.NotFoundException;
import be.store.scheduler.rules.StoreSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

@Service
public class EmployeeService {

    private final EmployeeRepository employees;
    private final SkillRepository skills;
    private final StoreSettingsRepository settings;
    private final InviteService inviteService;
    private final PasswordResetService passwordResetService;
    private final TokenService tokens;
    private final SessionInvalidator sessions;
    private final AuditService audit;
    private final Clock clock;

    public EmployeeService(EmployeeRepository employees, SkillRepository skills, StoreSettingsRepository settings,
                           InviteService inviteService, PasswordResetService passwordResetService,
                           TokenService tokens, SessionInvalidator sessions, AuditService audit, Clock clock) {
        this.employees = employees;
        this.skills = skills;
        this.settings = settings;
        this.inviteService = inviteService;
        this.passwordResetService = passwordResetService;
        this.tokens = tokens;
        this.sessions = sessions;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Employee> listForOverview() {
        return employees.findAllForOverview();
    }

    @Transactional(readOnly = true)
    public Employee get(Long employeeId) {
        Employee employee = find(employeeId);
        employee.getSkills().size();
        return employee;
    }

    @Transactional
    public Employee create(EmployeeForm form) {
        Set<String> codes = resolveSkills(form.getSkillIds()).stream().map(Skill::getCode).collect(Collectors.toSet());
        return inviteService.invite(new NewEmployee(form.getFirstName(), form.getLastName(), form.getEmail(),
                form.getRole(), codes, maxMinutesOverride(form), Hours.toMinutes(form.getMinHoursPerWeek()),
                form.isCoreStaff()));
    }

    @Transactional
    public Employee update(Long employeeId, EmployeeForm form, Long actorId) {
        Employee employee = find(employeeId);
        String newEmail = Employee.normalizeEmail(form.getEmail());
        if (employees.existsByEmailIgnoreCaseAndIdNot(newEmail, employeeId)) {
            throw new DuplicateEmailException(newEmail);
        }
        if (employeeId.equals(actorId) && employee.getRole() == Role.ADMIN && form.getRole() != Role.ADMIN) {
            throw new BusinessRuleException("employee.error.ownRole");
        }
        Map<String, Object> before = snapshot(employee);
        boolean emailChanged = !employee.getEmail().equals(newEmail);
        boolean roleChanged = employee.getRole() != form.getRole();

        employee.updateDetails(form.getFirstName(), form.getLastName(), newEmail, form.getRole());
        employee.replaceSkills(resolveSkills(form.getSkillIds()));
        employee.setMaxMinutesPerWeek(maxMinutesOverride(form));
        employee.setMinMinutesPerWeek(Hours.toMinutes(form.getMinHoursPerWeek()));
        employee.setCoreStaff(form.isCoreStaff());

        Map<String, Object> after = snapshot(employee);
        if (!before.equals(after)) {
            audit.record(AuditAction.EMPLOYEE_UPDATED, Target.of(employee), before, after);
        }
        if (roleChanged && !employeeId.equals(actorId)) {
            sessions.expireAllSessions(employeeId);
        }
        if (emailChanged && employee.isActive() && employee.isInvitePending()) {
            inviteService.resendInvite(employeeId);
        }
        return employee;
    }

    @Transactional
    public void deactivate(Long employeeId, Long actorId) {
        Employee employee = find(employeeId);
        if (employeeId.equals(actorId)) {
            throw new BusinessRuleException("employee.error.deactivateSelf");
        }
        deactivate(employee);
    }

    @Transactional
    public void deactivate(Long employeeId) {
        deactivate(find(employeeId));
    }

    private void deactivate(Employee employee) {
        if (!employee.isActive()) {
            return;
        }
        if (employee.getRole() == Role.ADMIN && employees.countByRoleAndActiveTrue(Role.ADMIN) <= 1) {
            throw new BusinessRuleException("employee.error.lastAdmin");
        }
        employee.deactivate(Instant.now(clock));
        tokens.revokeAll(employee);
        sessions.expireAllSessions(employee.getId());
        audit.record(AuditAction.EMPLOYEE_DEACTIVATED, Target.of(employee),
                Map.of("active", true), Map.of("active", false));
    }

    @Transactional
    public void reactivate(Long employeeId) {
        Employee employee = find(employeeId);
        if (employee.isActive()) {
            return;
        }
        employee.reactivate();
        audit.record(AuditAction.EMPLOYEE_REACTIVATED, Target.of(employee),
                Map.of("active", false), Map.of("active", true));
    }

    @Transactional
    public void resendInvite(Long employeeId) {
        Employee employee = find(employeeId);
        if (!employee.isActive() || !employee.isInvitePending()) {
            throw new BusinessRuleException("employee.error.noInvitePending");
        }
        inviteService.resendInvite(employeeId);
    }

    @Transactional
    public void sendPasswordLink(Long employeeId) {
        Employee employee = find(employeeId);
        if (!employee.isActive()) {
            throw new BusinessRuleException("employee.error.inactive");
        }
        passwordResetService.sendLinkOnBehalfOf(employee);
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

    private Integer maxMinutesOverride(EmployeeForm form) {
        Integer minutes = Hours.toMinutes(form.getMaxHoursPerWeek());
        return Objects.equals(minutes, settings.current().getDefaultMaxMinutesPerWeek()) ? null : minutes;
    }

    private Set<Skill> resolveSkills(Set<Long> ids) {
        Set<Skill> resolved = new HashSet<>(skills.findAllById(ids));
        if (resolved.size() != ids.size()) {
            throw new NotFoundException("Unknown skill");
        }
        return resolved;
    }

    private static Map<String, Object> snapshot(Employee e) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("name", e.fullName());
        state.put("email", e.getEmail());
        state.put("role", e.getRole().name());
        state.put("skills", e.getSkills().stream().map(Skill::getCode).collect(Collectors.toCollection(TreeSet::new)));
        state.put("maxMinutesPerWeek", e.getMaxMinutesPerWeek());
        state.put("minMinutesPerWeek", e.getMinMinutesPerWeek());
        state.put("coreStaff", e.isCoreStaff());
        return state;
    }

    private Employee find(Long employeeId) {
        return employees.findById(employeeId)
                .orElseThrow(() -> new NotFoundException("Employee " + employeeId + " not found"));
    }
}
