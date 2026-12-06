package be.store.scheduler.shift;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "shift_template")
public class ShiftTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 60)
    private String name;

    @Convert(converter = DaysOfWeek.MaskConverter.class)
    @Column(name = "days_mask", nullable = false)
    private Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(name = "min_staff", nullable = false)
    private int minStaff;

    @Column(name = "max_staff", nullable = false)
    private int maxStaff;

    @ElementCollection
    @CollectionTable(name = "shift_template_requirement", joinColumns = @JoinColumn(name = "template_id"))
    private Set<TemplateRequirement> requirements = new HashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ShiftTemplate() {
    }

    public ShiftTemplate(Instant now) {
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(String name, Set<DayOfWeek> days, LocalTime startTime, LocalTime endTime, int minStaff,
                       int maxStaff, Set<TemplateRequirement> requirements, Instant now) {
        this.name = name.trim();
        this.days = EnumSet.copyOf(days);
        this.startTime = startTime;
        this.endTime = endTime;
        this.minStaff = minStaff;
        this.maxStaff = maxStaff;
        this.requirements.clear();
        this.requirements.addAll(requirements);
        this.updatedAt = now;
    }

    public boolean crossesMidnight() {
        return !endTime.isAfter(startTime);
    }

    public int durationMinutes() {
        long minutes = Duration.between(startTime, endTime).toMinutes();
        return (int) (minutes <= 0 ? minutes + 24 * 60 : minutes);
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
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

    public int getMinStaff() {
        return minStaff;
    }

    public int getMaxStaff() {
        return maxStaff;
    }

    public Set<TemplateRequirement> getRequirements() {
        return requirements;
    }
}
