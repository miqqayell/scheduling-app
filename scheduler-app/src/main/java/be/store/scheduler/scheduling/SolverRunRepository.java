package be.store.scheduler.scheduling;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;

public interface SolverRunRepository extends JpaRepository<SolverRun, Long> {

    Optional<SolverRun> findFirstByWeekIdOrderByStartedAtDescIdDesc(Long weekId);

    Optional<SolverRun> findFirstByWeekIdAndStatus(Long weekId, String status);

    @Modifying
    @Query("update SolverRun r set r.status = 'ERROR', r.finishedAt = :now where r.status = 'RUNNING'")
    int failRunning(Instant now);
}
