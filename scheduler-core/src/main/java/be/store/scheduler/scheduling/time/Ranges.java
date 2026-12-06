package be.store.scheduler.scheduling.time;

import be.store.scheduler.scheduling.model.AvailabilitySlot;
import be.store.scheduler.scheduling.model.DayPlan;
import be.store.scheduler.scheduling.model.EmployeeData;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class Ranges {

    private Ranges() {
    }

    public record Range(LocalTime start, LocalTime end) {

        public int minutes() {
            return (int) Duration.between(start, end).toMinutes();
        }

        public boolean contains(LocalTime from, LocalTime to) {
            return !start.isAfter(from) && !end.isBefore(to);
        }
    }

    public static List<Range> merged(EmployeeData employee, LocalDate date) {
        List<AvailabilitySlot> slots = new ArrayList<>(employee.availability().stream()
                .filter(a -> a.date().equals(date)).toList());
        slots.sort(Comparator.comparing(AvailabilitySlot::start));
        List<Range> result = new ArrayList<>();
        for (AvailabilitySlot slot : slots) {
            if (!result.isEmpty() && !slot.start().isAfter(result.getLast().end())) {
                Range last = result.removeLast();
                result.add(new Range(last.start(), slot.end().isAfter(last.end()) ? slot.end() : last.end()));
            } else {
                result.add(new Range(slot.start(), slot.end()));
            }
        }
        return result;
    }

    public static List<Range> usable(EmployeeData employee, DayPlan day, int minShiftMinutes) {
        List<Range> usable = new ArrayList<>();
        for (Range r : merged(employee, day.date())) {
            LocalTime start = r.start().isBefore(day.opensAt()) ? day.opensAt() : r.start();
            LocalTime end = r.end().isAfter(day.closesAt()) ? day.closesAt() : r.end();
            if (end.isAfter(start) && Duration.between(start, end).toMinutes() >= minShiftMinutes) {
                usable.add(new Range(start, end));
            }
        }
        return usable;
    }

    public static boolean availableFor(EmployeeData employee, LocalDate date, LocalTime from, LocalTime to) {
        return merged(employee, date).stream().anyMatch(r -> r.contains(from, to));
    }

    public static boolean preferred(EmployeeData employee, LocalDate date, LocalTime from, LocalTime to) {
        return employee.availability().stream()
                .anyMatch(a -> a.preferred() && a.date().equals(date) && !a.start().isAfter(from) && !a.end().isBefore(to));
    }
}
