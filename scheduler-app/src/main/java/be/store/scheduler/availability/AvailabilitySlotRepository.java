package be.store.scheduler.availability;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface AvailabilitySlotRepository extends JpaRepository<AvailabilitySlot, Long> {

    List<AvailabilitySlot> findByEmployeeIdAndDateBetweenOrderByDateAscStartTimeAsc(Long employeeId, LocalDate from, LocalDate to);

    List<AvailabilitySlot> findByEmployeeIdAndDateOrderByStartTimeAsc(Long employeeId, LocalDate date);

    List<AvailabilitySlot> findByDateBetweenOrderByDateAscStartTimeAsc(LocalDate from, LocalDate to);

    @Modifying
    @Query("delete from AvailabilitySlot s where s.employeeId = :employeeId and s.date between :from and :to")
    int deleteRange(Long employeeId, LocalDate from, LocalDate to);
}
