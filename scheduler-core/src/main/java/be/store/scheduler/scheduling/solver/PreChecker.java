package be.store.scheduler.scheduling.solver;

import be.store.scheduler.scheduling.model.DayPlan;
import be.store.scheduler.scheduling.model.Diagnostic;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.Shift;
import be.store.scheduler.scheduling.time.DayGrid;
import be.store.scheduler.scheduling.time.Labels;
import be.store.scheduler.scheduling.time.Ranges;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class PreChecker {

    public List<Diagnostic> check(SchedulingInput input) {
        List<Diagnostic> out = new ArrayList<>();
        List<String> silent = input.employees().stream()
                .filter(e -> e.active() && !e.submitted())
                .map(EmployeeData::name)
                .toList();
        if (!silent.isEmpty()) {
            out.add(Diagnostic.info("NO_AVAILABILITY",
                    Labels.people(silent.size()) + " did not fill in availability and count as not available: "
                            + String.join(", ", silent)));
        }

        for (DayPlan day : input.days()) {
            DayGrid grid = new DayGrid(day, input.settings().slotMinutes());
            LocalTime rangeStart = null;
            LocalTime rangeEnd = null;
            int rangeNeeded = 0;
            int rangeAvailable = 0;
            for (DayGrid.Slot slot : grid.slots()) {
                int available = availableCount(input, day, slot.start(), slot.end(), null);
                boolean short_ = available < slot.needed();
                if (short_ && rangeStart != null && rangeNeeded == slot.needed() && rangeAvailable == available) {
                    rangeEnd = slot.end();
                    continue;
                }
                if (rangeStart != null) {
                    out.add(shortage(day, rangeStart, rangeEnd, rangeNeeded, rangeAvailable));
                    rangeStart = null;
                }
                if (short_) {
                    rangeStart = slot.start();
                    rangeEnd = slot.end();
                    rangeNeeded = slot.needed();
                    rangeAvailable = available;
                }
            }
            if (rangeStart != null) {
                out.add(shortage(day, rangeStart, rangeEnd, rangeNeeded, rangeAvailable));
            }

            for (String skill : grid.slots().stream().flatMap(s -> s.skills().stream()).distinct().sorted().toList()) {
                missingSkill(input, day, grid, skill, out);
            }
            skillCheck(input, day, grid.first(), day.openingSkill(), "NO_OPENER_AVAILABLE", "open", out);
            skillCheck(input, day, grid.last(), day.closingSkill(), "NO_CLOSER_AVAILABLE", "close", out);
        }
        return out;
    }

    private static void missingSkill(SchedulingInput input, DayPlan day, DayGrid grid, String skill, List<Diagnostic> out) {
        LocalTime start = null;
        LocalTime end = null;
        for (DayGrid.Slot slot : grid.slots()) {
            boolean missing = slot.skills().contains(skill)
                    && availableCount(input, day, slot.start(), slot.end(), null) > 0
                    && availableCount(input, day, slot.start(), slot.end(), skill) == 0;
            if (missing) {
                start = start == null ? slot.start() : start;
                end = slot.end();
            } else if (start != null) {
                out.add(noSkill(input, day, start, end, skill));
                start = null;
            }
        }
        if (start != null) {
            out.add(noSkill(input, day, start, end, skill));
        }
    }

    private static Diagnostic noSkill(SchedulingInput input, DayPlan day, LocalTime start, LocalTime end, String skill) {
        return Diagnostic.error("NO_SKILL_AVAILABLE", day.date(), Labels.day(day.date()) + " " + Labels.range(start, end)
                + ": nobody who can do " + input.skillName(skill) + " is available.");
    }

    static int availableCount(SchedulingInput input, DayPlan day, LocalTime from, LocalTime to, String skill) {
        int count = 0;
        for (EmployeeData e : input.employees()) {
            if (!e.hasSkill(skill)) {
                continue;
            }
            Optional<Shift> fixed = input.lockedFor(e.id(), day.date());
            boolean locked = fixed.filter(s -> s.covers(from, to)).isPresent();
            boolean usable = fixed.isEmpty() && e.isSchedulable() && !input.isOff(e.id(), day.date()) && Ranges.usable(e, day, input.settings().minShiftMinutes()).stream()
                    .anyMatch(r -> r.contains(from, to));
            if (e.active() && (locked || usable)) {
                count++;
            }
        }
        return count;
    }

    private static Diagnostic shortage(DayPlan day, LocalTime start, LocalTime end, int needed, int available) {
        String who = available == 0 ? "nobody is available" : "only " + Labels.people(available) + (available == 1 ? " is" : " are") + " available";
        return Diagnostic.error("NOT_ENOUGH_AVAILABLE", day.date(),
                Labels.day(day.date()) + " " + Labels.range(start, end) + ": needs " + Labels.people(needed) + ", " + who + ".");
    }

    private static void skillCheck(SchedulingInput input, DayPlan day, DayGrid.Slot slot, String skill, String code,
                                   String verb, List<Diagnostic> out) {
        if (skill == null || slot.needed() == 0) {
            return;
        }
        if (availableCount(input, day, slot.start(), slot.end(), skill) == 0) {
            out.add(Diagnostic.error(code, day.date(), Labels.day(day.date()) + ": nobody who can " + verb + " ("
                    + input.skillName(skill) + ") is available at " + Labels.time(verb.equals("open") ? slot.start() : slot.end()) + "."));
        }
    }
}
