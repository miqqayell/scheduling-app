package be.store.scheduler.rules;

import be.store.scheduler.common.DaysOfWeek;
import be.store.scheduler.employee.Skill;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.Set;

@Entity
@Table(name = "coverage_rule")
public class CoverageRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Convert(converter = DaysOfWeek.MaskConverter.class)
    @Column(name = "days_mask", nullable = false)
    private Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(name = "min_people", nullable = false)
    private int minPeople;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "skill_id")
    private Skill skill;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CoverageRule() {
    }

    public CoverageRule(Instant now) {
        this.createdAt = now;
        this.updatedAt = now;
    }

    public CoverageRule(Set<DayOfWeek> days, LocalTime startTime, LocalTime endTime, int minPeople, Skill skill, Instant now) {
        this(now);
        update(days, startTime, endTime, minPeople, skill, now);
    }

    void update(Set<DayOfWeek> days, LocalTime startTime, LocalTime endTime, int minPeople, Skill skill, Instant now) {
        this.skill = skill;
        this.days = EnumSet.copyOf(days);
        this.startTime = startTime;
        this.endTime = endTime;
        this.minPeople = minPeople;
        this.updatedAt = now;
    }

    public boolean appliesTo(DayOfWeek day) {
        return days.contains(day);
    }

    public Long getId() {
        return id;
    }

    public Set<DayOfWeek> getDays() {
        return days;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public Skill getSkill() {
        return skill;
    }

    public int getMinPeople() {
        return minPeople;
    }
}
