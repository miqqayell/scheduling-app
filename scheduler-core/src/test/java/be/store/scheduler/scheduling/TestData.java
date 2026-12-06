package be.store.scheduler.scheduling;

import be.store.scheduler.scheduling.model.AvailabilitySlot;
import be.store.scheduler.scheduling.model.DayPlan;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.Settings;
import be.store.scheduler.scheduling.model.Shift;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class TestData {

    public static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);
    public static final Map<String, String> SKILLS = Map.of("OPEN", "Open the store", "CLOSE", "Close the store");

    private TestData() {
    }

    public static Settings settings() {
        return Settings.defaults().withTimeLimitSeconds(5);
    }

    public static LocalTime t(String time) {
        return LocalTime.parse(time);
    }

    public static DayPlan day(int index, String opens, String closes, int people) {
        return new DayPlan(MONDAY.plusDays(index), t(opens), t(closes),
                List.of(new DayPlan.CoverageNeed(t(opens), t(closes), people)), "OPEN", "CLOSE");
    }

    public static DayPlan dayWithoutSkills(int index, String opens, String closes, int people) {
        return new DayPlan(MONDAY.plusDays(index), t(opens), t(closes),
                List.of(new DayPlan.CoverageNeed(t(opens), t(closes), people)), null, null);
    }

    public static List<DayPlan> week(String opens, String closes) {
        List<DayPlan> days = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            days.add(day(i, opens, closes, 1));
        }
        return days;
    }

    public static AvailabilitySlot slot(int day, String start, String end) {
        return new AvailabilitySlot(MONDAY.plusDays(day), t(start), t(end), false);
    }

    public static AvailabilitySlot preferred(int day, String start, String end) {
        return new AvailabilitySlot(MONDAY.plusDays(day), t(start), t(end), true);
    }

    public static List<AvailabilitySlot> allWeek(String start, String end) {
        List<AvailabilitySlot> slots = new ArrayList<>();
        for (int d = 0; d < 7; d++) {
            slots.add(slot(d, start, end));
        }
        return slots;
    }

    public static EmployeeData person(String id, Set<String> skills, List<AvailabilitySlot> availability) {
        return new EmployeeData(id, id, skills, null, null, false, true, true, 0, availability);
    }

    public static EmployeeData withMaxHours(EmployeeData e, int hours) {
        return new EmployeeData(e.id(), e.name(), e.skills(), e.minMinutesPerWeek(), hours * 60, e.coreStaff(), e.active(),
                e.submitted(), e.approvedOvertimeMinutes(), e.availability());
    }

    public static EmployeeData withOvertime(EmployeeData e, int minutes) {
        return new EmployeeData(e.id(), e.name(), e.skills(), e.minMinutesPerWeek(), e.maxMinutesPerWeek(), e.coreStaff(),
                e.active(), e.submitted(), minutes, e.availability());
    }

    public static EmployeeData notSubmitted(EmployeeData e) {
        return new EmployeeData(e.id(), e.name(), e.skills(), e.minMinutesPerWeek(), e.maxMinutesPerWeek(), e.coreStaff(),
                e.active(), false, e.approvedOvertimeMinutes(), e.availability());
    }

    public static EmployeeData inactive(EmployeeData e) {
        return new EmployeeData(e.id(), e.name(), e.skills(), e.minMinutesPerWeek(), e.maxMinutesPerWeek(), e.coreStaff(),
                false, e.submitted(), e.approvedOvertimeMinutes(), e.availability());
    }

    public static Shift shift(String employee, int day, String start, String end) {
        return new Shift(employee, MONDAY.plusDays(day), t(start), t(end));
    }

    public static SchedulingInput input(List<DayPlan> days, List<EmployeeData> people) {
        return new SchedulingInput(days, people, List.of(), SKILLS, settings());
    }
}
