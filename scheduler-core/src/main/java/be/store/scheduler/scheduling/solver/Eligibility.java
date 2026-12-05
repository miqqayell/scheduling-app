package be.store.scheduler.scheduling.solver;

import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.ShiftData;
import be.store.scheduler.scheduling.time.TimeRanges;

/** Who may the solver put on a shift? Shared by the solver and the pre-checks so both use the same rule. */
public final class Eligibility {

    private Eligibility() {
    }

    /**
     * True when the solver may freely choose this employee for this shift: active, submitted availability,
     * available for the whole shift, and not removed from it by the manager.
     */
    public static boolean isAvailable(SchedulingInput input, EmployeeData employee, ShiftData shift) {
        return employee.isSchedulable()
                && TimeRanges.covers(employee.availability(), shift)
                && !input.isExcluded(employee.id(), shift.id());
    }

    /** True when the solver needs a decision variable: freely available, or locked in by the manager. */
    public static boolean needsVariable(SchedulingInput input, EmployeeData employee, ShiftData shift) {
        if (!employee.active()) {
            return false;
        }
        return input.isLockedIn(employee.id(), shift.id()) || isAvailable(input, employee, shift);
    }
}
