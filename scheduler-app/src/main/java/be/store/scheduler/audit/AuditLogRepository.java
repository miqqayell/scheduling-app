package be.store.scheduler.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface AuditLogRepository extends Repository<AuditLogEntry, Long> {

    AuditLogEntry save(AuditLogEntry entry);

    Page<AuditLogEntry> findAllByOrderByOccurredAtDescIdDesc(Pageable pageable);

    Page<AuditLogEntry> findByActionInOrderByOccurredAtDescIdDesc(Collection<AuditAction> actions, Pageable pageable);

    @Query("""
            select e from AuditLogEntry e
            where (e.weekStart = :weekStart or (e.targetType = 'WEEK' and e.targetId = :weekId)) and e.action in :actions
            order by e.occurredAt desc, e.id desc""")
    Page<AuditLogEntry> findForWeek(LocalDate weekStart, String weekId, Collection<AuditAction> actions, Pageable pageable);

    List<AuditLogEntry> findByActionOrderByIdAsc(AuditAction action);

    List<AuditLogEntry> findByTargetTypeAndTargetIdOrderByIdAsc(String targetType, String targetId);
}
