package be.store.scheduler.scheduling.validation;

/**
 * One broken hard rule in a schedule.
 *
 * @param employeeId null for shift-level rules (staffing, skills)
 * @param shiftId    null for week-level rules (weekly hours, consecutive days)
 */
public record Violation(Rule rule, String employeeId, String shiftId, String message) {

    public enum Rule {
        UNKNOWN_REFERENCE(false),
        DUPLICATE_ASSIGNMENT(false),
        INACTIVE_EMPLOYEE(true),
        OUTSIDE_AVAILABILITY(true),
        UNDERSTAFFED(false),
        OVERSTAFFED(false),
        MISSING_SKILL(false),
        OVERLAP(true),
        WEEKLY_HOURS(true),
        DAILY_HOURS(true),
        SHIFTS_PER_DAY(true),
        MIN_REST(true),
        CONSECUTIVE_DAYS(true),
        LOCK_NOT_KEPT(false),
        EXCLUSION_NOT_KEPT(false);

        private final boolean employeeLevel;

        Rule(boolean employeeLevel) {
            this.employeeLevel = employeeLevel;
        }

        /** True for rules about one person's week (hours, rest, overlap...), false for shift coverage rules. */
        public boolean employeeLevel() {
            return employeeLevel;
        }
    }
}
