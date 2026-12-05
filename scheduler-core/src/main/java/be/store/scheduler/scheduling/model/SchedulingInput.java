package be.store.scheduler.scheduling.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Plain input for the solver: no JPA entities, no Spring. */
public record SchedulingInput(
        List<EmployeeData> employees,
        List<ShiftData> shifts,
        List<LockedAssignment> locked,
        Settings settings) {

    public SchedulingInput {
        employees = employees == null ? List.of() : List.copyOf(employees);
        shifts = shifts == null ? List.of() : List.copyOf(shifts);
        locked = locked == null ? List.of() : List.copyOf(locked);
        settings = settings == null ? Settings.defaults() : settings;
    }

    public Map<String, EmployeeData> employeesById() {
        return employees.stream().collect(Collectors.toMap(EmployeeData::id, Function.identity()));
    }

    public Map<String, ShiftData> shiftsById() {
        return shifts.stream().collect(Collectors.toMap(ShiftData::id, Function.identity()));
    }

    public boolean isLockedIn(String employeeId, String shiftId) {
        return locked.stream().anyMatch(l -> l.assigned()
                && l.employeeId().equals(employeeId) && l.shiftId().equals(shiftId));
    }

    public boolean isExcluded(String employeeId, String shiftId) {
        return locked.stream().anyMatch(l -> !l.assigned()
                && l.employeeId().equals(employeeId) && l.shiftId().equals(shiftId));
    }

    public SchedulingInput withLocked(List<LockedAssignment> newLocked) {
        return new SchedulingInput(employees, shifts, newLocked, settings);
    }

    public SchedulingInput withSettings(Settings newSettings) {
        return new SchedulingInput(employees, shifts, locked, Objects.requireNonNull(newSettings));
    }
}
