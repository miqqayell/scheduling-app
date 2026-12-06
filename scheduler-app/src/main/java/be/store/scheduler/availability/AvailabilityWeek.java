package be.store.scheduler.availability;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "availability_week")
public class AvailabilityWeek {

    @EmbeddedId
    private Key id;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(length = 300)
    private String note;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AvailabilityWeek() {
    }

    public AvailabilityWeek(Long employeeId, LocalDate weekStart, Instant now) {
        this.id = new Key(employeeId, weekStart);
        this.updatedAt = now;
    }

    public void submit(Instant now) {
        if (submittedAt == null) {
            submittedAt = now;
        }
        updatedAt = now;
    }

    void touch(Instant now) {
        updatedAt = now;
    }

    void setNote(String note, Instant now) {
        this.note = note == null || note.isBlank() ? null : note.trim();
        this.updatedAt = now;
    }

    public boolean isSubmitted() {
        return submittedAt != null;
    }

    public Long getEmployeeId() {
        return id.employeeId;
    }

    public LocalDate getWeekStart() {
        return id.weekStart;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public String getNote() {
        return note;
    }

    @Embeddable
    public record Key(@Column(name = "employee_id") Long employeeId,
                      @Column(name = "week_start") LocalDate weekStart) implements Serializable {
    }
}
