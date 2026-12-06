package be.store.scheduler.scheduling.solver;

import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.ShiftData;
import be.store.scheduler.scheduling.time.TimeRanges;

public final class Eligibility {
    private Eligibility() {
    }

    public static boolean isAvailable(SchedulingInput input, EmployeeData employee, ShiftData shift) {
        return employee.isSchedulable()
                && TimeRanges.covers(employee.availability(), shift)
                && !input.isExcluded(employee.id(), shift.id());
    }

    public static boolean needsVariable(SchedulingInput input, EmployeeData employee, ShiftData shift) {
        if (!employee.active()) {
            return false;
        }
        return input.isLockedIn(employee.id(), shift.id()) || isAvailable(input, employee, shift);
    }
}
