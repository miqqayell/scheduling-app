package be.store.scheduler.rules;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;

@Entity
@Table(name = "store_settings")
public class StoreSettings {

    public static final short SINGLETON_ID = 1;

    @Id
    private Short id;

    @Column(name = "default_max_minutes_per_week", nullable = false)
    private int defaultMaxMinutesPerWeek;

    @Column(name = "max_minutes_per_day", nullable = false)
    private int maxMinutesPerDay;

    @Column(name = "max_shifts_per_day", nullable = false)
    private int maxShiftsPerDay;

    @Column(name = "min_rest_minutes", nullable = false)
    private int minRestMinutes;

    @Column(name = "max_consecutive_days", nullable = false)
    private int maxConsecutiveDays;

    @Column(name = "solver_time_limit_seconds", nullable = false)
    private int solverTimeLimitSeconds;

    @Column(name = "hours_warning_minutes", nullable = false)
    private int hoursWarningMinutes;

    @Column(name = "store_opens_at", nullable = false)
    private LocalTime storeOpensAt;

    @Column(name = "store_closes_at", nullable = false)
    private LocalTime storeClosesAt;

    @Column(name = "reminder_hours_before", nullable = false, length = 40)
    private String reminderHoursBefore;

    @Column(name = "weight_min_hours_shortfall", nullable = false)
    private int weightMinHoursShortfall;

    @Column(name = "weight_fairness_deviation", nullable = false)
    private int weightFairnessDeviation;

    @Column(name = "weight_preferred_slot", nullable = false)
    private int weightPreferredSlot;

    @Column(name = "retention_days", nullable = false)
    private int retentionDays;

    @Column(name = "availability_deadline_day", nullable = false)
    private int availabilityDeadlineDay;

    @Column(name = "availability_deadline_time", nullable = false)
    private LocalTime availabilityDeadlineTime;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StoreSettings() {
    }

    public void update(SettingsForm f, Instant now) {
        defaultMaxMinutesPerWeek = minutes(f.getDefaultMaxHoursPerWeek());
        maxMinutesPerDay = minutes(f.getMaxHoursPerDay());
        maxShiftsPerDay = f.getMaxShiftsPerDay();
        minRestMinutes = minutes(f.getMinRestHours());
        maxConsecutiveDays = f.getMaxConsecutiveDays();
        solverTimeLimitSeconds = f.getSolverTimeLimitSeconds();
        hoursWarningMinutes = minutes(f.getHoursWarning());
        storeOpensAt = f.getStoreOpensAt();
        storeClosesAt = f.getStoreClosesAt();
        reminderHoursBefore = f.normalizedReminders();
        weightMinHoursShortfall = f.getWeightMinHoursShortfall();
        weightFairnessDeviation = f.getWeightFairnessDeviation();
        weightPreferredSlot = f.getWeightPreferredSlot();
        retentionDays = f.getRetentionDays();
        availabilityDeadlineDay = f.getDeadlineDay().getValue();
        availabilityDeadlineTime = f.getDeadlineTime();
        updatedAt = now;
    }

    private static int minutes(java.math.BigDecimal hours) {
        return be.store.scheduler.employee.Hours.toMinutes(hours);
    }

    public DayOfWeek getAvailabilityDeadlineDay() {
        return DayOfWeek.of(availabilityDeadlineDay);
    }

    public LocalTime getAvailabilityDeadlineTime() {
        return availabilityDeadlineTime;
    }

    public List<Integer> reminderHours() {
        return Arrays.stream(reminderHoursBefore.split(","))
                .map(String::trim).filter(x -> !x.isEmpty()).map(Integer::valueOf).toList();
    }

    public Short getId() {
        return id;
    }

    public int getDefaultMaxMinutesPerWeek() {
        return defaultMaxMinutesPerWeek;
    }

    public int getMaxMinutesPerDay() {
        return maxMinutesPerDay;
    }

    public int getMaxShiftsPerDay() {
        return maxShiftsPerDay;
    }

    public int getMinRestMinutes() {
        return minRestMinutes;
    }

    public int getMaxConsecutiveDays() {
        return maxConsecutiveDays;
    }

    public int getSolverTimeLimitSeconds() {
        return solverTimeLimitSeconds;
    }

    public int getHoursWarningMinutes() {
        return hoursWarningMinutes;
    }

    public LocalTime getStoreOpensAt() {
        return storeOpensAt;
    }

    public LocalTime getStoreClosesAt() {
        return storeClosesAt;
    }

    public String getReminderHoursBefore() {
        return reminderHoursBefore;
    }

    public int getWeightMinHoursShortfall() {
        return weightMinHoursShortfall;
    }

    public int getWeightFairnessDeviation() {
        return weightFairnessDeviation;
    }

    public int getWeightPreferredSlot() {
        return weightPreferredSlot;
    }

    public int getRetentionDays() {
        return retentionDays;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
