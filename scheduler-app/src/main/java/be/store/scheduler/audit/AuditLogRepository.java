package be.store.scheduler.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

import java.util.List;

public interface AuditLogRepository extends Repository<AuditLogEntry, Long> {

    AuditLogEntry save(AuditLogEntry entry);

    Page<AuditLogEntry> findAllByOrderByOccurredAtDescIdDesc(Pageable pageable);

    List<AuditLogEntry> findByActionOrderByIdAsc(AuditAction action);

    List<AuditLogEntry> findByTargetTypeAndTargetIdOrderByIdAsc(String targetType, String targetId);
}
