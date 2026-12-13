package be.store.scheduler.availability;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "availability_reminder")
public class AvailabilityReminder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "week_start", nullable = false)
    private LocalDate weekStart;

    @Column(nullable = false)
    private int recipients;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;

    protected AvailabilityReminder() {
    }

    public AvailabilityReminder(LocalDate weekStart, int recipients, Instant sentAt) {
        this.weekStart = weekStart;
        this.recipients = recipients;
        this.sentAt = sentAt;
    }

    public LocalDate getWeekStart() {
        return weekStart;
    }

    public Instant getSentAt() {
        return sentAt;
    }
}
