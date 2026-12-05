package be.store.scheduler.scheduling.io;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

/**
 * The JSON format of a sample week, written to be easy to type by hand (hours, "HH:mm" times, day keys).
 * {@link WeekFileLoader} turns it into a {@link be.store.scheduler.scheduling.model.SchedulingInput}.
 *
 * <pre>
 * availability: { "MON": ["07:00-13:00", "17:00-22:00*"] }   // "*" = preferred, "22:00-02:00" crosses midnight
 * </pre>
 */
public record WeekFile(
        String description,
        LocalDate weekStart,
        SettingsJson settings,
        List<ShiftTemplateJson> shiftTemplates,
        List<EmployeeJson> employees,
        List<LockJson> locked) {

    /** Every field is optional; missing ones take the defaults from {@code Settings.defaults()}. */
    public record SettingsJson(
            Double defaultMaxHoursPerWeek,
            Double maxHoursPerDay,
            Integer maxShiftsPerDay,
            Double minRestHours,
            Integer maxConsecutiveDays,
            Integer solverTimeLimitSeconds) {
    }

    public record ShiftTemplateJson(
            String name,
            List<String> days,
            LocalTime start,
            LocalTime end,
            int minStaff,
            int maxStaff,
            Map<String, Integer> requires) {
    }

    public record EmployeeJson(
            String id,
            String name,
            String role,
            List<String> skills,
            Double minHoursPerWeek,
            Double maxHoursPerWeek,
            Boolean coreStaff,
            Boolean active,
            Boolean submitted,
            Integer approvedOvertimeMinutes,
            Map<String, List<String>> availability,
            String note) {
    }

    /** {@code shift} is the generated shift id, e.g. "THU-Closing". {@code assigned=false} means "keep this person off". */
    public record LockJson(String employee, String shift, Boolean assigned) {
    }
}
