package be.store.scheduler.availability;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface AvailabilityWeekRepository extends JpaRepository<AvailabilityWeek, AvailabilityWeek.Key> {

    @Query("select w from AvailabilityWeek w where w.id.employeeId = :employeeId and w.id.weekStart between :from and :to")
    List<AvailabilityWeek> findForEmployee(Long employeeId, LocalDate from, LocalDate to);

    @Query("select w from AvailabilityWeek w where w.id.weekStart = :weekStart")
    List<AvailabilityWeek> findForWeek(LocalDate weekStart);
}
