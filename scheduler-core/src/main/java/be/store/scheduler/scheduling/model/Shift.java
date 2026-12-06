package be.store.scheduler.scheduling.model;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Objects;

public record Shift(String employeeId, LocalDate date, LocalTime start, LocalTime end) {

    public Shift {
        Objects.requireNonNull(employeeId, "employeeId");
        Objects.requireNonNull(date, "date");
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("Shift must end after it starts");
        }
    }

    public int minutes() {
        return (int) Duration.between(start, end).toMinutes();
    }

    public boolean covers(LocalTime from, LocalTime to) {
        return !start.isAfter(from) && !end.isBefore(to);
    }
}
