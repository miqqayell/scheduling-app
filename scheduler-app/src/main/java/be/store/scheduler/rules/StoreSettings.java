package be.store.scheduler.rules;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalTime;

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

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StoreSettings() {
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
