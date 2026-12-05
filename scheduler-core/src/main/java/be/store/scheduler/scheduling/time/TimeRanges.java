package be.store.scheduler.scheduling.time;

import be.store.scheduler.scheduling.model.AvailabilitySlot;
import be.store.scheduler.scheduling.model.ShiftData;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Small, pure helpers for time-range logic shared by the solver, the pre-checks and the validator. */
public final class TimeRanges {

    private TimeRanges() {
    }

    /**
     * The "covers the whole shift" rule: true when the employee's availability includes every minute of
     * {@code [start, end]}. Slots that touch or overlap are merged first, so "07:00–13:00" + "13:00–17:00"
     * covers a 10:00–15:00 shift. A slot that only covers part of the shift does not count.
     */
    public static boolean covers(List<AvailabilitySlot> slots, LocalDateTime start, LocalDateTime end) {
        for (Range merged : merge(slots)) {
            if (!merged.start().isAfter(start) && !merged.end().isBefore(end)) {
                return true;
            }
        }
        return false;
    }

    public static boolean covers(List<AvailabilitySlot> slots, ShiftData shift) {
        return covers(slots, shift.start(), shift.end());
    }

    /** True when the shift lies entirely inside slots the employee marked as preferred. */
    public static boolean coveredByPreferred(List<AvailabilitySlot> slots, ShiftData shift) {
        return covers(slots.stream().filter(AvailabilitySlot::preferred).toList(), shift);
    }

    /** Two shifts overlap if they share at least one minute. Back-to-back shifts (13:00 end, 13:00 start) do not. */
    public static boolean overlap(ShiftData a, ShiftData b) {
        return a.start().isBefore(b.end()) && b.start().isBefore(a.end());
    }

    /**
     * True when working both shifts would break the minimum-rest rule. The rule only applies between
     * shifts on different days (decision: shifts on the same day are limited by the daily limits instead,
     * otherwise "Afternoon 13–17 + Closing 17–22" would be impossible).
     */
    public static boolean violatesRest(ShiftData a, ShiftData b, int minRestMinutes) {
        if (a.date().equals(b.date()) || overlap(a, b)) {
            return false;
        }
        ShiftData first = a.start().isBefore(b.start()) ? a : b;
        ShiftData second = first == a ? b : a;
        long gap = Duration.between(first.end(), second.start()).toMinutes();
        return gap < minRestMinutes;
    }

    static List<Range> merge(List<AvailabilitySlot> slots) {
        List<AvailabilitySlot> sorted = new ArrayList<>(slots);
        sorted.sort(Comparator.comparing(AvailabilitySlot::start));
        List<Range> result = new ArrayList<>();
        for (AvailabilitySlot slot : sorted) {
            if (!result.isEmpty() && !slot.start().isAfter(result.getLast().end())) {
                Range last = result.removeLast();
                LocalDateTime end = slot.end().isAfter(last.end()) ? slot.end() : last.end();
                result.add(new Range(last.start(), end));
            } else {
                result.add(new Range(slot.start(), slot.end()));
            }
        }
        return result;
    }

    record Range(LocalDateTime start, LocalDateTime end) {
    }
}
