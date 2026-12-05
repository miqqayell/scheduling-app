package be.store.scheduler.scheduling.model;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * A time range in which an employee said they can work.
 * Stored as date-times so ranges that cross midnight need no special handling.
 */
public record AvailabilitySlot(LocalDateTime start, LocalDateTime end, boolean preferred) {

    public AvailabilitySlot {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("Availability end must be after start: " + start + " – " + end);
        }
    }
}
