package be.store.scheduler.scheduling.model;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * One concrete shift in the week. A shift belongs to the date it starts on,
 * even when it ends after midnight.
 */
public record ShiftData(
        String id,
        String name,
        LocalDateTime start,
        LocalDateTime end,
        int minStaff,
        int maxStaff,
        List<SkillRequirement> requirements) {

    public ShiftData {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("Shift " + id + ": end must be after start");
        }
        if (minStaff < 0 || maxStaff < minStaff) {
            throw new IllegalArgumentException("Shift " + id + ": need 0 <= minStaff <= maxStaff");
        }
        requirements = requirements == null ? List.of() : List.copyOf(requirements);
    }

    public LocalDate date() {
        return start.toLocalDate();
    }

    public int durationMinutes() {
        return Math.toIntExact(Duration.between(start, end).toMinutes());
    }
}
