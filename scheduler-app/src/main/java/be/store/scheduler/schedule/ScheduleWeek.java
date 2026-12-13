package be.store.scheduler.schedule;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Entity
@Table(name = "schedule_week")
public class ScheduleWeek {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "week_start", nullable = false, unique = true)
    private LocalDate weekStart;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private WeekStatus status = WeekStatus.COLLECTING_AVAILABILITY;

    @Column(name = "availability_deadline", nullable = false)
    private Instant availabilityDeadline;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @OneToMany(mappedBy = "week", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("date")
    private List<WeekDayOverride> overrides = new ArrayList<>();

    protected ScheduleWeek() {
    }

    public ScheduleWeek(LocalDate weekStart, Instant availabilityDeadline, Instant createdAt) {
        this.weekStart = weekStart;
        this.availabilityDeadline = availabilityDeadline;
        this.createdAt = createdAt;
    }

    public Optional<WeekDayOverride> overrideFor(LocalDate date) {
        return overrides.stream().filter(o -> o.getDate().equals(date)).findFirst();
    }

    public void putOverride(WeekDayOverride override) {
        overrides.removeIf(o -> o.getDate().equals(override.getDate()));
        overrides.add(override);
    }

    public void removeOverride(LocalDate date) {
        overrides.removeIf(o -> o.getDate().equals(date));
    }

    public void markDraft() {
        if (status == WeekStatus.COLLECTING_AVAILABILITY) {
            status = WeekStatus.DRAFT;
        }
    }

    public void publish(Instant now) {
        status = WeekStatus.PUBLISHED;
        publishedAt = now;
    }

    public void unpublish() {
        status = WeekStatus.DRAFT;
        publishedAt = null;
    }

    public boolean isPublished() {
        return status == WeekStatus.PUBLISHED;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public boolean isDeadlinePassed(Instant now) {
        return !now.isBefore(availabilityDeadline);
    }

    public int isoWeek() {
        return Weeks.isoWeek(weekStart);
    }

    public LocalDate weekEnd() {
        return weekStart.plusDays(6);
    }

    public Long getId() {
        return id;
    }

    public LocalDate getWeekStart() {
        return weekStart;
    }

    public WeekStatus getStatus() {
        return status;
    }

    public Instant getAvailabilityDeadline() {
        return availabilityDeadline;
    }

    public List<WeekDayOverride> getOverrides() {
        return overrides;
    }
}
