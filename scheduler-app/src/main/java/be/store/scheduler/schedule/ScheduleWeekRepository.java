package be.store.scheduler.schedule;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
