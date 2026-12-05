package be.store.scheduler.scheduling.model;

import java.util.Objects;

/**
 * A decision the manager made by hand that the solver must keep.
 *
 * @param assigned true = this employee must work this shift (fixed to 1, even outside availability: "Add anyway");
 *                 false = this employee must NOT work this shift (a manual removal, fixed to 0)
 */
public record LockedAssignment(String employeeId, String shiftId, boolean assigned) {

    public LockedAssignment {
        Objects.requireNonNull(employeeId, "employeeId");
        Objects.requireNonNull(shiftId, "shiftId");
    }

    public static LockedAssignment assign(String employeeId, String shiftId) {
        return new LockedAssignment(employeeId, shiftId, true);
    }

    public static LockedAssignment exclude(String employeeId, String shiftId) {
        return new LockedAssignment(employeeId, shiftId, false);
    }
}
