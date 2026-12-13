package be.store.scheduler.audit;

import be.store.scheduler.auth.CurrentUser;
import be.store.scheduler.employee.Employee;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

@Service
public class AuditService {

    public static final String SYSTEM = "System";

    private final AuditLogRepository repository;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public AuditService(AuditLogRepository repository, JsonMapper jsonMapper, Clock clock) {
        this.repository = repository;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    public record Target(String type, String id, String label, LocalDate weekStart) {

        public Target(String type, String id, String label) {
            this(type, id, label, null);
        }

        public Target inWeek(LocalDate monday) {
            return new Target(type, id, label, monday);
        }

        public static Target of(Employee employee) {
            return new Target("EMPLOYEE", String.valueOf(employee.getId()), employee.shortName());
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public AuditLogEntry record(AuditAction action, Target target, Object before, Object after) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CurrentUser user) {
            return save(user.id(), user.shortName(), action, target, before, after);
        }
        return save(null, SYSTEM, action, target, before, after);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public AuditLogEntry recordAs(Employee actor, AuditAction action, Target target, Object before, Object after) {
        return save(actor.getId(), actor.shortName(), action, target, before, after);
    }

    private AuditLogEntry save(Long actorId, String actorName, AuditAction action, Target target, Object before, Object after) {
        return repository.save(new AuditLogEntry(
                Instant.now(clock),
                actorId,
                actorName,
                action,
                target == null ? null : target.type(),
                target == null ? null : target.id(),
                target == null ? null : target.label(),
                toJson(before),
                toJson(after),
                target == null ? null : target.weekStart()));
    }

    private String toJson(Object state) {
        return state == null ? null : jsonMapper.writeValueAsString(state);
    }
}
