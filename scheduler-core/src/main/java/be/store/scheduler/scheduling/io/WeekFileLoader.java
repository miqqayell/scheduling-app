package be.store.scheduler.scheduling.io;

import be.store.scheduler.scheduling.model.AvailabilitySlot;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.LockedAssignment;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.Settings;
import be.store.scheduler.scheduling.model.ShiftData;
import be.store.scheduler.scheduling.model.SkillRequirement;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Reads a {@link WeekFile} JSON and expands shift templates into the shifts of that week. */
public final class WeekFileLoader {

    private static final Map<String, DayOfWeek> DAY_KEYS = Map.of(
            "MON", DayOfWeek.MONDAY, "TUE", DayOfWeek.TUESDAY, "WED", DayOfWeek.WEDNESDAY,
            "THU", DayOfWeek.THURSDAY, "FRI", DayOfWeek.FRIDAY, "SAT", DayOfWeek.SATURDAY,
            "SUN", DayOfWeek.SUNDAY);

    private final ObjectMapper mapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true);

    public SchedulingInput load(Path path) throws IOException {
        try (InputStream in = Files.newInputStream(path)) {
            return load(in);
        }
    }

    public SchedulingInput load(InputStream in) throws IOException {
        return toInput(mapper.readValue(in, WeekFile.class));
    }

    public SchedulingInput toInput(WeekFile file) {
        Objects.requireNonNull(file.weekStart(), "weekStart is required");
        if (file.weekStart().getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new IllegalArgumentException("weekStart must be a Monday, got " + file.weekStart());
        }
        Settings settings = toSettings(file.settings());
        List<ShiftData> shifts = expandTemplates(file.weekStart(), nullToEmpty(file.shiftTemplates()));
        Set<String> shiftIds = new HashSet<>();
        shifts.forEach(s -> {
            if (!shiftIds.add(s.id())) {
                throw new IllegalArgumentException("Duplicate shift id " + s.id());
            }
        });

        List<EmployeeData> employees = new ArrayList<>();
        Set<String> employeeIds = new HashSet<>();
        for (WeekFile.EmployeeJson e : nullToEmpty(file.employees())) {
            if (!employeeIds.add(e.id())) {
                throw new IllegalArgumentException("Duplicate employee id " + e.id());
            }
            employees.add(toEmployee(file.weekStart(), e));
        }

        List<LockedAssignment> locked = new ArrayList<>();
        for (WeekFile.LockJson l : nullToEmpty(file.locked())) {
            if (!employeeIds.contains(l.employee())) {
                throw new IllegalArgumentException("Lock refers to unknown employee " + l.employee());
            }
            if (!shiftIds.contains(l.shift())) {
                throw new IllegalArgumentException("Lock refers to unknown shift " + l.shift() + " (known: " + shiftIds + ")");
            }
            locked.add(new LockedAssignment(l.employee(), l.shift(), l.assigned() == null || l.assigned()));
        }
        return new SchedulingInput(employees, shifts, locked, settings);
    }

    /** Shift ids look like "THU-Closing": day key + template name without spaces. */
    public static String shiftId(DayOfWeek day, String templateName) {
        return day.name().substring(0, 3) + "-" + templateName.replace(" ", "");
    }

    private static Settings toSettings(WeekFile.SettingsJson json) {
        Settings d = Settings.defaults();
        if (json == null) {
            return d;
        }
        return new Settings(
                json.defaultMaxHoursPerWeek() != null ? minutes(json.defaultMaxHoursPerWeek()) : d.defaultMaxMinutesPerWeek(),
                json.maxHoursPerDay() != null ? minutes(json.maxHoursPerDay()) : d.maxMinutesPerDay(),
                json.maxShiftsPerDay() != null ? json.maxShiftsPerDay() : d.maxShiftsPerDay(),
                json.minRestHours() != null ? minutes(json.minRestHours()) : d.minRestMinutes(),
                json.maxConsecutiveDays() != null ? json.maxConsecutiveDays() : d.maxConsecutiveDays(),
                json.solverTimeLimitSeconds() != null ? json.solverTimeLimitSeconds() : d.solverTimeLimitSeconds(),
                d.numSearchWorkers(),
                d.weights());
    }

    private static List<ShiftData> expandTemplates(LocalDate monday, List<WeekFile.ShiftTemplateJson> templates) {
        List<ShiftData> shifts = new ArrayList<>();
        for (DayOfWeek day : DayOfWeek.values()) {
            for (WeekFile.ShiftTemplateJson t : templates) {
                List<String> days = t.days() == null ? List.of("ALL") : t.days();
                if (!days.contains("ALL") && !days.contains(day.name().substring(0, 3))) {
                    continue;
                }
                LocalDate date = monday.plusDays(day.getValue() - 1L);
                LocalDateTime start = date.atTime(t.start());
                LocalDateTime end = endAfter(start, t.end());
                List<SkillRequirement> reqs = new ArrayList<>();
                if (t.requires() != null) {
                    new LinkedHashMap<>(t.requires()).forEach((skill, count) -> reqs.add(new SkillRequirement(skill, count)));
                }
                shifts.add(new ShiftData(shiftId(day, t.name()), t.name(), start, end, t.minStaff(), t.maxStaff(), reqs));
            }
        }
        return shifts;
    }

    private static EmployeeData toEmployee(LocalDate monday, WeekFile.EmployeeJson e) {
        List<AvailabilitySlot> slots = new ArrayList<>();
        if (e.availability() != null) {
            e.availability().forEach((dayKey, ranges) -> {
                DayOfWeek day = DAY_KEYS.get(dayKey);
                if (day == null) {
                    throw new IllegalArgumentException("Employee " + e.id() + ": unknown day key " + dayKey);
                }
                LocalDate date = monday.plusDays(day.getValue() - 1L);
                for (String range : ranges) {
                    slots.add(parseSlot(e.id(), date, range));
                }
            });
        }
        return new EmployeeData(
                e.id(),
                e.name(),
                e.skills() == null ? Set.of() : Set.copyOf(e.skills()),
                e.minHoursPerWeek() == null ? null : minutes(e.minHoursPerWeek()),
                e.maxHoursPerWeek() == null ? null : minutes(e.maxHoursPerWeek()),
                Boolean.TRUE.equals(e.coreStaff()),
                e.active() == null || e.active(),
                e.submitted() == null || e.submitted(),
                e.approvedOvertimeMinutes() == null ? 0 : e.approvedOvertimeMinutes(),
                slots);
    }

    private static AvailabilitySlot parseSlot(String employeeId, LocalDate date, String raw) {
        String text = raw.trim();
        boolean preferred = text.endsWith("*");
        if (preferred) {
            text = text.substring(0, text.length() - 1).trim();
        }
        String[] parts = text.split("-");
        if (parts.length != 2) {
            throw new IllegalArgumentException("Employee " + employeeId + ": bad range '" + raw + "', expected HH:mm-HH:mm");
        }
        LocalDateTime start = date.atTime(LocalTime.parse(parts[0].trim()));
        LocalDateTime end = endAfter(start, LocalTime.parse(parts[1].trim()));
        return new AvailabilitySlot(start, end, preferred);
    }

    /** An end time at or before the start time means the range ends the next day (crosses midnight). */
    private static LocalDateTime endAfter(LocalDateTime start, LocalTime endTime) {
        LocalDateTime end = start.toLocalDate().atTime(endTime);
        return end.isAfter(start) ? end : end.plusDays(1);
    }

    private static int minutes(double hours) {
        return (int) Math.round(hours * 60);
    }

    private static <T> List<T> nullToEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }
}
