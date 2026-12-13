package be.store.scheduler.schedule;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface ShiftRemovalRepository extends JpaRepository<ShiftRemoval, Long> {

    List<ShiftRemoval> findByWeekId(Long weekId);

    boolean existsByWeekIdAndEmployeeIdAndDate(Long weekId, Long employeeId, LocalDate date);

    @Modifying
    @Query("delete from ShiftRemoval r where r.weekId = :weekId and r.employeeId = :employeeId and r.date = :date")
    int undo(Long weekId, Long employeeId, LocalDate date);
}
