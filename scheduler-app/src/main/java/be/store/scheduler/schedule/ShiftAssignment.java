package be.store.scheduler.schedule;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(name = "shift_assignment")
public class ShiftAssignment {

    public enum Source { SOLVER, MANUAL }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "week_id", nullable = false)
    private Long weekId;

    @Column(name = "employee_id", nullable = false)
    private Long employeeId;

    @Column(name = "day_date", nullable = false)
    private LocalDate date;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Source source;

    @Column(nullable = false)
    private boolean locked;

    @Column(name = "solver_run_id")
    private Long solverRunId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "changed_after_publish", nullable = false)
    private boolean changedAfterPublish;

    protected ShiftAssignment() {
    }

    public ShiftAssignment(Long weekId, Long employeeId, LocalDate date, LocalTime startTime, LocalTime endTime,
                           Source source, boolean locked, Long solverRunId, Instant createdAt) {
        this.weekId = weekId;
        this.employeeId = employeeId;
        this.date = date;
        this.startTime = startTime;
        this.endTime = endTime;
        this.source = source;
        this.locked = locked;
        this.solverRunId = solverRunId;
        this.createdAt = createdAt;
    }

    void moveTo(LocalDate newDate, LocalTime start, LocalTime end) {
        date = newDate;
        startTime = start;
        endTime = end;
        source = Source.MANUAL;
        locked = true;
    }

    void setLocked(boolean locked) {
        this.locked = locked;
    }

    void markChangedAfterPublish() {
        changedAfterPublish = true;
    }

    void clearChangedAfterPublish() {
        changedAfterPublish = false;
    }

    public boolean isChangedAfterPublish() {
        return changedAfterPublish;
    }

    public int minutes() {
        return (int) Duration.between(startTime, endTime).toMinutes();
    }

    public Long getId() {
        return id;
    }

    public Long getWeekId() {
        return weekId;
    }

    public Long getEmployeeId() {
        return employeeId;
    }

    public LocalDate getDate() {
        return date;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public Source getSource() {
        return source;
    }

    public boolean isLocked() {
        return locked;
    }

    public Long getSolverRunId() {
        return solverRunId;
    }
}
