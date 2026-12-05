package be.store.scheduler.scheduling.model;

/**
 * A plain-language message for the manager.
 *
 * @param code     stable machine-readable code (e.g. {@code NOT_ENOUGH_STAFF}, {@code MISSING_SKILL})
 * @param shiftId  the shift it is about, or null
 * @param skill    the skill it is about, or null
 */
public record Diagnostic(Severity severity, String code, String shiftId, String skill, String message) {

    public enum Severity { ERROR, WARNING, INFO }

    public static Diagnostic error(String code, String shiftId, String skill, String message) {
        return new Diagnostic(Severity.ERROR, code, shiftId, skill, message);
    }

    public static Diagnostic warning(String code, String shiftId, String skill, String message) {
        return new Diagnostic(Severity.WARNING, code, shiftId, skill, message);
    }

    public static Diagnostic info(String code, String message) {
        return new Diagnostic(Severity.INFO, code, null, null, message);
    }
}
