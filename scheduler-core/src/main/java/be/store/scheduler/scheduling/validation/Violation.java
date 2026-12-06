package be.store.scheduler.scheduling.validation;

import java.time.LocalDate;

public record Violation(Rule rule, String employeeId, LocalDate date, String message) {

    public enum Rule {
        UNKNOWN_EMPLOYEE,
        INACTIVE_EMPLOYEE,
        OUTSIDE_AVAILABILITY,
        OUTSIDE_STORE_HOURS,
        TOO_SHORT,
        TOO_LONG,
        TWO_SHIFTS_SAME_DAY,
        DAILY_HOURS,
        WEEKLY_HOURS,
        MIN_REST,
        CONSECUTIVE_DAYS,
        LOCK_NOT_KEPT
    }
}
