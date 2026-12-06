package be.store.scheduler.auth;

import be.store.scheduler.audit.AuditAction;
import be.store.scheduler.audit.AuditService;
import be.store.scheduler.audit.AuditService.Target;
import be.store.scheduler.common.NotFoundException;
import be.store.scheduler.employee.DuplicateEmailException;
import be.store.scheduler.employee.Employee;
import be.store.scheduler.employee.EmployeeRepository;
import be.store.scheduler.employee.NewEmployee;
import be.store.scheduler.employee.Skill;
import be.store.scheduler.employee.SkillRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

@Service
public class InviteService {

    private final EmployeeRepository employees;
    private final SkillRepository skills;
    private final TokenService tokens;
    private final AuthMails mails;
    private final AuditService audit;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public InviteService(EmployeeRepository employees, SkillRepository skills, TokenService tokens, AuthMails mails,
                         AuditService audit, PasswordEncoder passwordEncoder, Clock clock) {
        this.employees = employees;
        this.skills = skills;
        this.tokens = tokens;
        this.mails = mails;
        this.audit = audit;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    public record InvitePreview(String firstName, String email) {
    }

    @Transactional
    public Employee invite(NewEmployee command) {
        String email = Employee.normalizeEmail(command.email());
        if (employees.existsByEmailIgnoreCase(email)) {
            throw new DuplicateEmailException(email);
        }
        Employee employee = new Employee(command.firstName(), command.lastName(), email, command.role(), Instant.now(clock));
        employee.setMaxMinutesPerWeek(command.maxMinutesPerWeek());
        employee.setMinMinutesPerWeek(command.minMinutesPerWeek());
        employee.setCoreStaff(command.coreStaff());
        for (String code : command.skillCodes()) {
            Skill skill = skills.findByCode(code).orElseThrow(() -> new NotFoundException("Unknown skill " + code));
            employee.getSkills().add(skill);
        }
        employees.save(employee);

        String raw = tokens.issue(employee, TokenType.INVITE);
        mails.sendInvite(employee, raw);
        audit.record(AuditAction.EMPLOYEE_INVITED, Target.of(employee), null, Map.of(
                "name", employee.fullName(),
                "role", employee.getRole().name(),
                "skills", new TreeSet<>(command.skillCodes())));
        return employee;
    }

    @Transactional
    public void resendInvite(Long employeeId) {
        Employee employee = employees.findById(employeeId)
                .orElseThrow(() -> new NotFoundException("Employee " + employeeId + " not found"));
        if (!employee.isActive() || !employee.isInvitePending()) {
            throw new IllegalStateException("Only active employees who have not set a password can get a new invite");
        }
        String raw = tokens.issue(employee, TokenType.INVITE);
        mails.sendInvite(employee, raw);
        audit.record(AuditAction.INVITE_RESENT, Target.of(employee), null, null);
    }

    @Transactional(readOnly = true)
    public Optional<InvitePreview> preview(String rawToken) {
        return tokens.findUsable(rawToken, TokenType.INVITE)
                .map(AuthToken::getEmployee)
                .filter(Employee::isInvitePending)
                .map(e -> new InvitePreview(e.getFirstName(), e.getEmail()));
    }

    @Transactional
    public Employee accept(String rawToken, String newPassword) {
        AuthToken token = tokens.findUsable(rawToken, TokenType.INVITE)
                .filter(t -> t.getEmployee().isInvitePending())
                .orElseThrow(InvalidTokenException::new);
        Employee employee = token.getEmployee();
        employee.setPassword(passwordEncoder.encode(newPassword));
        employee.acceptPrivacyNotice(Instant.now(clock));
        tokens.markUsed(token);
        audit.recordAs(employee, AuditAction.INVITE_ACCEPTED, Target.of(employee), null, null);
        return employee;
    }
}
