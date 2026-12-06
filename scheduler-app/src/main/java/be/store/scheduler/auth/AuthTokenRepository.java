package be.store.scheduler.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;

public interface AuthTokenRepository extends JpaRepository<AuthToken, Long> {

    Optional<AuthToken> findByTokenHash(String tokenHash);

    @Modifying
    @Query("update AuthToken t set t.usedAt = :now where t.employee.id = :employeeId and t.usedAt is null")
    int revokeAll(Long employeeId, Instant now);

    @Modifying
    @Query("update AuthToken t set t.usedAt = :now where t.employee.id = :employeeId and t.type = :type and t.usedAt is null")
    int revokeAll(Long employeeId, TokenType type, Instant now);
}
