package be.store.scheduler.scheduling.io;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

public record WeekFile(
        String description,
        LocalDate weekStart,
        SettingsJson settings,
        List<ShiftTemplateJson> shiftTemplates,
        List<EmployeeJson> employees,
        List<LockJson> locked) {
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

    public record LockJson(String employee, String shift, Boolean assigned) {
    }
}
