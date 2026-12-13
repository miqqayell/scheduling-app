package be.store.scheduler.availability;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AvailabilityReminderRepository extends JpaRepository<AvailabilityReminder, Long> {

    Optional<AvailabilityReminder> findFirstByWeekStartOrderBySentAtDesc(LocalDate weekStart);

    @Query("select distinct r.weekStart from AvailabilityReminder r where r.weekStart >= :from order by r.weekStart")
    List<LocalDate> remindedWeeksFrom(LocalDate from);
}
