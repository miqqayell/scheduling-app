package be.store.scheduler.scheduling.time;

import be.store.scheduler.scheduling.model.AvailabilitySlot;
import be.store.scheduler.scheduling.model.ShiftData;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class TimeRanges {
    private TimeRanges() {
    }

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

    public static boolean coveredByPreferred(List<AvailabilitySlot> slots, ShiftData shift) {
        return covers(slots.stream().filter(AvailabilitySlot::preferred).toList(), shift);
    }

    public static boolean overlap(ShiftData a, ShiftData b) {
        return a.start().isBefore(b.end()) && b.start().isBefore(a.end());
    }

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
