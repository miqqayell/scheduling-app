package be.store.scheduler.schedule;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ScheduleWeekRepository extends JpaRepository<ScheduleWeek, Long> {

    @EntityGraph(attributePaths = "overrides")
    Optional<ScheduleWeek> findByWeekStart(LocalDate weekStart);

    @EntityGraph(attributePaths = "overrides")
    List<ScheduleWeek> findByWeekStartBetweenOrderByWeekStartAsc(LocalDate from, LocalDate to);

    @EntityGraph(attributePaths = "overrides")
    Optional<ScheduleWeek> findWithOverridesById(Long id);

    List<ScheduleWeek> findByStatusOrderByWeekStartAsc(WeekStatus status);

    List<ScheduleWeek> findAllByOrderByWeekStartDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from ScheduleWeek w where w.id = :id")
    Optional<ScheduleWeek> findForUpdate(Long id);
}
