package be.store.scheduler.scheduling.model;

import java.util.Objects;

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
