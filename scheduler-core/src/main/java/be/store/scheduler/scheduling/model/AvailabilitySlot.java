package be.store.scheduler.scheduling.model;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Objects;

public record AvailabilitySlot(LocalDate date, LocalTime start, LocalTime end, boolean preferred) {

    public AvailabilitySlot {
        Objects.requireNonNull(date, "date");
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("Availability must end after it starts: " + date + " " + start + "-" + end);
        }
    }
}
