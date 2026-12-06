package be.store.scheduler.rules;

import be.store.scheduler.employee.Hours;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.stream.Collectors;

public class SettingsForm {

    @NotNull(message = "{validation.required}")
    @DecimalMin(value = "1", message = "{validation.hours.range}")
    @DecimalMax(value = "60", message = "{validation.hours.range}")
    private BigDecimal defaultMaxHoursPerWeek;

    @NotNull(message = "{validation.required}")
    @DecimalMin(value = "1", message = "{validation.hoursPerDay.range}")
    @DecimalMax(value = "16", message = "{validation.hoursPerDay.range}")
    private BigDecimal maxHoursPerDay;

    @NotNull(message = "{validation.required}")
    @Min(value = 1, message = "{validation.number.range}")
    @Max(value = 4, message = "{validation.number.range}")
    private Integer maxShiftsPerDay;

    @NotNull(message = "{validation.required}")
    @DecimalMin(value = "0", message = "{validation.rest.range}")
    @DecimalMax(value = "24", message = "{validation.rest.range}")
    private BigDecimal minRestHours;

    @NotNull(message = "{validation.required}")
    @Min(value = 1, message = "{validation.number.range}")
    @Max(value = 7, message = "{validation.number.range}")
    private Integer maxConsecutiveDays;

    @NotNull(message = "{validation.required}")
    private DayOfWeek deadlineDay;

    @NotNull(message = "{validation.required}")
    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime deadlineTime;

    @NotNull(message = "{validation.required}")
    @Pattern(regexp = "^\\s*\\d{1,3}(\\s*,\\s*\\d{1,3})*\\s*$", message = "{validation.reminders}")
    private String reminderHoursBefore;

    @NotNull(message = "{validation.required}")
    @DecimalMin(value = "0", message = "{validation.hours.range}")
    @DecimalMax(value = "60", message = "{validation.hours.range}")
    private BigDecimal hoursWarning;

    @NotNull(message = "{validation.required}")
    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime storeOpensAt;

    @NotNull(message = "{validation.required}")
    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime storeClosesAt;

    @NotNull(message = "{validation.required}")
    @Min(value = 5, message = "{validation.solverTime.range}")
    @Max(value = 300, message = "{validation.solverTime.range}")
    private Integer solverTimeLimitSeconds;

    @NotNull(message = "{validation.required}")
    @Min(value = 0, message = "{validation.weight.range}")
    @Max(value = 1000, message = "{validation.weight.range}")
    private Integer weightMinHoursShortfall;

    @NotNull(message = "{validation.required}")
    @Min(value = 0, message = "{validation.weight.range}")
    @Max(value = 1000, message = "{validation.weight.range}")
    private Integer weightFairnessDeviation;

    @NotNull(message = "{validation.required}")
    @Min(value = 0, message = "{validation.weight.range}")
    @Max(value = 1000, message = "{validation.weight.range}")
    private Integer weightPreferredSlot;

    @NotNull(message = "{validation.required}")
    @Min(value = 30, message = "{validation.retention.range}")
    @Max(value = 3650, message = "{validation.retention.range}")
    private Integer retentionDays;

    public static SettingsForm of(StoreSettings s) {
        SettingsForm f = new SettingsForm();
        f.defaultMaxHoursPerWeek = Hours.fromMinutes(s.getDefaultMaxMinutesPerWeek());
        f.maxHoursPerDay = Hours.fromMinutes(s.getMaxMinutesPerDay());
        f.maxShiftsPerDay = s.getMaxShiftsPerDay();
        f.minRestHours = Hours.fromMinutes(s.getMinRestMinutes());
        f.maxConsecutiveDays = s.getMaxConsecutiveDays();
        f.deadlineDay = s.getAvailabilityDeadlineDay();
        f.deadlineTime = s.getAvailabilityDeadlineTime();
        f.reminderHoursBefore = s.getReminderHoursBefore().replace(",", ", ");
        f.hoursWarning = Hours.fromMinutes(s.getHoursWarningMinutes());
        f.storeOpensAt = s.getStoreOpensAt();
        f.storeClosesAt = s.getStoreClosesAt();
        f.solverTimeLimitSeconds = s.getSolverTimeLimitSeconds();
        f.weightMinHoursShortfall = s.getWeightMinHoursShortfall();
        f.weightFairnessDeviation = s.getWeightFairnessDeviation();
        f.weightPreferredSlot = s.getWeightPreferredSlot();
        f.retentionDays = s.getRetentionDays();
        return f;
    }

    public String normalizedReminders() {
        return Arrays.stream(reminderHoursBefore.split(","))
                .map(String::trim).filter(x -> !x.isEmpty()).map(Integer::valueOf).distinct()
                .sorted(Comparator.reverseOrder()).map(String::valueOf).collect(Collectors.joining(","));
    }

    public BigDecimal getDefaultMaxHoursPerWeek() {
        return defaultMaxHoursPerWeek;
    }

    public void setDefaultMaxHoursPerWeek(BigDecimal v) {
        this.defaultMaxHoursPerWeek = v;
    }

    public BigDecimal getMaxHoursPerDay() {
        return maxHoursPerDay;
    }

    public void setMaxHoursPerDay(BigDecimal v) {
        this.maxHoursPerDay = v;
    }

    public Integer getMaxShiftsPerDay() {
        return maxShiftsPerDay;
    }

    public void setMaxShiftsPerDay(Integer v) {
        this.maxShiftsPerDay = v;
    }

    public BigDecimal getMinRestHours() {
        return minRestHours;
    }

    public void setMinRestHours(BigDecimal v) {
        this.minRestHours = v;
    }

    public Integer getMaxConsecutiveDays() {
        return maxConsecutiveDays;
    }

    public void setMaxConsecutiveDays(Integer v) {
        this.maxConsecutiveDays = v;
    }

    public DayOfWeek getDeadlineDay() {
        return deadlineDay;
    }

    public void setDeadlineDay(DayOfWeek v) {
        this.deadlineDay = v;
    }

    public LocalTime getDeadlineTime() {
        return deadlineTime;
    }

    public void setDeadlineTime(LocalTime v) {
        this.deadlineTime = v;
    }

    public String getReminderHoursBefore() {
        return reminderHoursBefore;
    }

    public void setReminderHoursBefore(String v) {
        this.reminderHoursBefore = v;
    }

    public BigDecimal getHoursWarning() {
        return hoursWarning;
    }

    public void setHoursWarning(BigDecimal v) {
        this.hoursWarning = v;
    }

    public LocalTime getStoreOpensAt() {
        return storeOpensAt;
    }

    public void setStoreOpensAt(LocalTime v) {
        this.storeOpensAt = v;
    }

    public LocalTime getStoreClosesAt() {
        return storeClosesAt;
    }

    public void setStoreClosesAt(LocalTime v) {
        this.storeClosesAt = v;
    }

    public Integer getSolverTimeLimitSeconds() {
        return solverTimeLimitSeconds;
    }

    public void setSolverTimeLimitSeconds(Integer v) {
        this.solverTimeLimitSeconds = v;
    }

    public Integer getWeightMinHoursShortfall() {
        return weightMinHoursShortfall;
    }

    public void setWeightMinHoursShortfall(Integer v) {
        this.weightMinHoursShortfall = v;
    }

    public Integer getWeightFairnessDeviation() {
        return weightFairnessDeviation;
    }

    public void setWeightFairnessDeviation(Integer v) {
        this.weightFairnessDeviation = v;
    }

    public Integer getWeightPreferredSlot() {
        return weightPreferredSlot;
    }

    public void setWeightPreferredSlot(Integer v) {
        this.weightPreferredSlot = v;
    }

    public Integer getRetentionDays() {
        return retentionDays;
    }

    public void setRetentionDays(Integer v) {
        this.retentionDays = v;
    }
}
