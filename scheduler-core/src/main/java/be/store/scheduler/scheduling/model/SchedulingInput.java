package be.store.scheduler.scheduling.model;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

public record SchedulingInput(
        List<DayPlan> days,
        List<EmployeeData> employees,
        List<Shift> locked,
        List<DayOff> daysOff,
        Map<String, String> skillNames,
        Settings settings) {

    public SchedulingInput {
        days = days == null ? List.of() : List.copyOf(days);
        employees = employees == null ? List.of() : List.copyOf(employees);
        locked = locked == null ? List.of() : List.copyOf(locked);
        daysOff = daysOff == null ? List.of() : List.copyOf(daysOff);
        skillNames = skillNames == null ? Map.of() : Map.copyOf(skillNames);
        settings = settings == null ? Settings.defaults() : settings;
    }

    public SchedulingInput(List<DayPlan> days, List<EmployeeData> employees, List<Shift> locked,
                           Map<String, String> skillNames, Settings settings) {
        this(days, employees, locked, List.of(), skillNames, settings);
    }

    public Map<String, EmployeeData> employeesById() {
        return employees.stream().collect(Collectors.toMap(EmployeeData::id, Function.identity()));
    }

    public Optional<DayPlan> day(LocalDate date) {
        return days.stream().filter(d -> d.date().equals(date)).findFirst();
    }

    public Optional<Shift> lockedFor(String employeeId, LocalDate date) {
        return locked.stream().filter(s -> s.employeeId().equals(employeeId) && s.date().equals(date)).findFirst();
    }

    public boolean isOff(String employeeId, LocalDate date) {
        return daysOff.contains(new DayOff(employeeId, date));
    }

    public String skillName(String code) {
        return code == null ? "" : skillNames.getOrDefault(code, code);
    }

    public SchedulingInput withSettings(Settings newSettings) {
        return new SchedulingInput(days, employees, locked, daysOff, skillNames, newSettings);
    }

    public SchedulingInput withLocked(List<Shift> newLocked) {
        return new SchedulingInput(days, employees, newLocked, daysOff, skillNames, settings);
    }

    public SchedulingInput withDaysOff(List<DayOff> newDaysOff) {
        return new SchedulingInput(days, employees, locked, newDaysOff, skillNames, settings);
    }
}
