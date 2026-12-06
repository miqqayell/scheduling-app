package be.store.scheduler.schedule;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(name = "week_day_override")
public class WeekDayOverride {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "week_id")
    private ScheduleWeek week;

    @Column(name = "day_date", nullable = false)
    private LocalDate date;

    @Column(name = "opens_at", nullable = false)
    private LocalTime opensAt;

    @Column(name = "closes_at", nullable = false)
    private LocalTime closesAt;

    @Column(length = 200)
    private String note;

    protected WeekDayOverride() {
    }

    public WeekDayOverride(ScheduleWeek week, LocalDate date, LocalTime opensAt, LocalTime closesAt, String note) {
        this.week = week;
        this.date = date;
        this.opensAt = opensAt;
        this.closesAt = closesAt;
        this.note = note == null || note.isBlank() ? null : note.trim();
    }

    public LocalDate getDate() {
        return date;
    }

    public LocalTime getOpensAt() {
        return opensAt;
    }

    public LocalTime getClosesAt() {
        return closesAt;
    }

    public String getNote() {
        return note;
    }
}
