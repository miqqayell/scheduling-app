package be.store.scheduler.scheduling.model;

import java.time.LocalDate;

public record Diagnostic(Severity severity, String code, LocalDate date, String message) {

    public enum Severity { ERROR, WARNING, INFO }

    public static Diagnostic error(String code, LocalDate date, String message) {
        return new Diagnostic(Severity.ERROR, code, date, message);
    }

    public static Diagnostic warning(String code, LocalDate date, String message) {
        return new Diagnostic(Severity.WARNING, code, date, message);
    }

    public static Diagnostic info(String code, String message) {
        return new Diagnostic(Severity.INFO, code, null, message);
    }
}
