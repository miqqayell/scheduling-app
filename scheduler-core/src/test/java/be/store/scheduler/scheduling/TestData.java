package be.store.scheduler.scheduling;

import be.store.scheduler.scheduling.model.AvailabilitySlot;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.Settings;
import be.store.scheduler.scheduling.model.ShiftData;
import be.store.scheduler.scheduling.model.SkillRequirement;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Tiny builders for solver test scenarios. Day 0 = Monday 14 Dec 2026. */
public final class TestData {

    public static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);

    private TestData() {
    }

    public static Settings settings() {
        return Settings.defaults().withTimeLimitSeconds(5);
    }

    public static LocalDateTime at(int day, String time) {
        return MONDAY.plusDays(day).atTime(LocalTime.parse(time));
    }

    /** {@code requirements} like "CLOSE:1", "CASH_COUNT:1". End before start = crosses midnight. */
    public static ShiftData shift(String id, int day, String start, String end, int min, int max, String... requirements) {
        LocalDateTime s = at(day, start);
        LocalDateTime e = at(day, end);
        if (!e.isAfter(s)) {
            e = e.plusDays(1);
        }
        List<SkillRequirement> reqs = new ArrayList<>();
        for (String r : requirements) {
            String[] parts = r.split(":");
            reqs.add(new SkillRequirement(parts[0], Integer.parseInt(parts[1])));
        }
        String name = id.contains("-") ? id.substring(id.indexOf('-') + 1) : id;
        return new ShiftData(id, name, s, e, min, max, reqs);
    }

    public static AvailabilitySlot slot(int day, String start, String end) {
        return new AvailabilitySlot(at(day, start), at(day, end), false);
    }

    public static AvailabilitySlot preferred(int day, String start, String end) {
        return new AvailabilitySlot(at(day, start), at(day, end), true);
    }

    /** Available 07:00–22:00 every day of the week. */
    public static List<AvailabilitySlot> allWeek() {
        List<AvailabilitySlot> slots = new ArrayList<>();
        for (int d = 0; d < 7; d++) {
            slots.add(slot(d, "07:00", "22:00"));
        }
        return slots;
    }

    public static EmployeeData employee(String id, Set<String> skills, List<AvailabilitySlot> availability) {
        return new EmployeeData(id, id, skills, null, null, false, true, true, 0, availability);
    }

    public static EmployeeData employee(String id, List<AvailabilitySlot> availability) {
        return employee(id, Set.of(), availability);
    }

    public static EmployeeData withMaxHours(EmployeeData e, int hours) {
        return new EmployeeData(e.id(), e.name(), e.skills(), e.minMinutesPerWeek(), hours * 60, e.coreStaff(),
                e.active(), e.submitted(), e.approvedOvertimeMinutes(), e.availability());
    }

    public static EmployeeData withOvertime(EmployeeData e, int minutes) {
        return new EmployeeData(e.id(), e.name(), e.skills(), e.minMinutesPerWeek(), e.maxMinutesPerWeek(), e.coreStaff(),
                e.active(), e.submitted(), minutes, e.availability());
    }

    public static EmployeeData inactive(EmployeeData e) {
        return new EmployeeData(e.id(), e.name(), e.skills(), e.minMinutesPerWeek(), e.maxMinutesPerWeek(), e.coreStaff(),
                false, e.submitted(), e.approvedOvertimeMinutes(), e.availability());
    }

    public static EmployeeData notSubmitted(EmployeeData e) {
        return new EmployeeData(e.id(), e.name(), e.skills(), e.minMinutesPerWeek(), e.maxMinutesPerWeek(), e.coreStaff(),
                e.active(), false, e.approvedOvertimeMinutes(), e.availability());
    }
}
