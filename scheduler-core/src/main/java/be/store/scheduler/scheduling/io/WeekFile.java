package be.store.scheduler.scheduling.io;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonPropertyOrder({"description", "weekStart", "settings", "openingSkill", "closingSkill", "skills", "days", "employees", "locked", "daysOff"})
public record WeekFile(
        String description,
        LocalDate weekStart,
        SettingsJson settings,
        String openingSkill,
        String closingSkill,
        Map<String, String> skills,
        Map<String, DayJson> days,
        List<EmployeeJson> employees,
        List<LockJson> locked,
        List<DayOffJson> daysOff) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SettingsJson(Integer slotMinutes, Double minShiftHours, Double maxShiftHours,
                               Double usualMinShiftHours, Double usualMaxShiftHours, Double maxHoursPerWeek,
                               Double maxHoursPerDay, Double minRestHours, Integer maxConsecutiveDays,
                               Integer timeLimitSeconds) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record DayJson(String hours, List<String> needs) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonPropertyOrder({"id", "name", "skills", "coreStaff", "minHoursPerWeek", "maxHoursPerWeek", "active", "submitted",
            "approvedOvertimeMinutes", "availability"})
    public record EmployeeJson(String id, String name, List<String> skills, Boolean coreStaff, Double minHoursPerWeek,
                               Double maxHoursPerWeek, Boolean active, Boolean submitted, Integer approvedOvertimeMinutes,
                               Map<String, List<String>> availability) {
    }

    public record LockJson(String employee, String day, String from, String to) {
    }

    public record DayOffJson(String employee, String day) {
    }
}
