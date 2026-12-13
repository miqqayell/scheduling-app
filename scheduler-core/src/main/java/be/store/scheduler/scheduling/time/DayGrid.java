package be.store.scheduler.scheduling.time;

import be.store.scheduler.scheduling.model.DayPlan;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public final class DayGrid {

    private final DayPlan day;
    private final List<Slot> slots;

    public DayGrid(DayPlan day, int slotMinutes) {
        this.day = day;
        List<Slot> list = new ArrayList<>();
        LocalTime start = day.opensAt();
        int index = 0;
        while (start.isBefore(day.closesAt())) {
            LocalTime end = start.plusMinutes(slotMinutes);
            if (end.isAfter(day.closesAt()) || end.isBefore(start)) {
                end = day.closesAt();
            }
            int minutes = (int) Duration.between(start, end).toMinutes();
            list.add(new Slot(index++, start, end, minutes, day.neededAt(start, end), day.skillsNeededAt(start, end)));
            start = end;
        }
        this.slots = List.copyOf(list);
    }

    public DayPlan day() {
        return day;
    }

    public LocalDate date() {
        return day.date();
    }

    public List<Slot> slots() {
        return slots;
    }

    public Slot first() {
        return slots.getFirst();
    }

    public Slot last() {
        return slots.getLast();
    }

    public int size() {
        return slots.size();
    }

    public int neededMinutes() {
        return slots.stream().mapToInt(s -> s.needed() * s.minutes()).sum();
    }

    public record Slot(int index, LocalTime start, LocalTime end, int minutes, int needed, List<String> skills) {
    }
}
