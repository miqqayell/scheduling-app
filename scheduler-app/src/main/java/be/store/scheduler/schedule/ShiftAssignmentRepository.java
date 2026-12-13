package be.store.scheduler.schedule;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface ShiftAssignmentRepository extends JpaRepository<ShiftAssignment, Long> {

    List<ShiftAssignment> findByWeekIdOrderByDateAscStartTimeAsc(Long weekId);

    List<ShiftAssignment> findByWeekIdAndLockedTrue(Long weekId);

    List<ShiftAssignment> findByEmployeeIdAndDateBetweenOrderByDateAscStartTimeAsc(Long employeeId, LocalDate from, LocalDate to);

    @Query("""
            select a from ShiftAssignment a, ScheduleWeek w
            where w.id = a.weekId and w.status = be.store.scheduler.schedule.WeekStatus.PUBLISHED
              and a.employeeId = :employeeId and a.date between :from and :to
            order by a.date, a.startTime""")
    List<ShiftAssignment> findPublished(Long employeeId, LocalDate from, LocalDate to);

    @Modifying
    @Query("delete from ShiftAssignment a where a.weekId = :weekId and a.locked = false")
    int deleteUnlocked(Long weekId);
}
