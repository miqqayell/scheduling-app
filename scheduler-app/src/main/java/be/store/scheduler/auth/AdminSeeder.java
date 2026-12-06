package be.store.scheduler.auth;

import be.store.scheduler.audit.AuditAction;
import be.store.scheduler.audit.AuditService;
import be.store.scheduler.audit.AuditService.Target;
import be.store.scheduler.common.AppProperties;
import be.store.scheduler.employee.Employee;
import be.store.scheduler.employee.EmployeeRepository;
import be.store.scheduler.employee.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

@Component
public class AdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);

    private final AppProperties properties;
    private final EmployeeRepository employees;
    private final PasswordEncoder passwordEncoder;
    private final AuditService audit;
    private final Clock clock;

    public AdminSeeder(AppProperties properties, EmployeeRepository employees, PasswordEncoder passwordEncoder,
                       AuditService audit, Clock clock) {
        this.properties = properties;
        this.employees = employees;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        AppProperties.Admin admin = properties.admin();
        if (admin.email() == null || admin.email().isBlank()) {
            log.warn("ADMIN_EMAIL is not set; no admin account is created");
            return;
        }
        if (employees.existsByEmailIgnoreCase(admin.email())) {
            return;
        }
        if (admin.password() == null || admin.password().length() < PasswordRules.MIN_LENGTH) {
            throw new IllegalStateException("ADMIN_PASSWORD must be set and at least " + PasswordRules.MIN_LENGTH
                    + " characters long to create the admin account");
        }
        Employee employee = new Employee(admin.firstName(), admin.lastName(), admin.email(), Role.ADMIN, Instant.now(clock));
        employee.setPassword(passwordEncoder.encode(admin.password()));
        employees.save(employee);
        audit.record(AuditAction.ADMIN_SEEDED, Target.of(employee), null, null);
        log.info("Admin account created");
    }
}
