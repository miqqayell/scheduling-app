package be.store.scheduler.scheduling.solver;

import be.store.scheduler.scheduling.model.DayPlan;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.Settings;
import be.store.scheduler.scheduling.model.Shift;
import be.store.scheduler.scheduling.time.DayGrid;
import be.store.scheduler.scheduling.time.Ranges;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class FairShare {

    private FairShare() {
    }

    static Map<String, Integer> targets(SchedulingInput input) {
        long demand = input.days().stream()
                .mapToLong(d -> new DayGrid(d, input.settings().slotMinutes()).neededMinutes()).sum();
        Map<String, Integer> potential = new HashMap<>();
        List<EmployeeData> everyone = new ArrayList<>();
        for (EmployeeData e : input.employees()) {
            potential.put(e.id(), potentialMinutes(input, e));
            everyone.add(e);
        }
        Map<String, Integer> targets = new HashMap<>();
        waterFill(everyone, potential, demand, targets);
        return targets;
    }

    static int potentialMinutes(SchedulingInput input, EmployeeData e) {
        Settings s = input.settings();
        int dayCap = Math.min(s.maxShiftMinutes(), s.maxMinutesPerDay());
        int total = 0;
        for (DayPlan day : input.days()) {
            Optional<Shift> fixed = input.lockedFor(e.id(), day.date());
            if (fixed.isPresent()) {
                total += fixed.get().minutes();
                continue;
            }
            if (!e.isSchedulable() || input.isOff(e.id(), day.date())) {
                continue;
            }
            int longest = Ranges.usable(e, day, s.minShiftMinutes()).stream().mapToInt(Ranges.Range::minutes).max().orElse(0);
            total += Math.min(longest, dayCap);
        }
        return Math.min(total, e.weeklyCapMinutes(s));
    }

    private static long waterFill(List<EmployeeData> group, Map<String, Integer> potential, long amount,
                                  Map<String, Integer> targets) {
        List<EmployeeData> open = new ArrayList<>(group);
        open.sort((a, b) -> Integer.compare(potential.get(a.id()), potential.get(b.id())));
        long left = Math.max(0, amount);
        while (!open.isEmpty()) {
            long level = left / open.size();
            EmployeeData smallest = open.getFirst();
            int cap = potential.get(smallest.id());
            if (cap <= level) {
                targets.put(smallest.id(), cap);
                left -= cap;
                open.removeFirst();
            } else {
                for (EmployeeData e : open) {
                    targets.put(e.id(), (int) level);
                }
                left -= level * open.size();
                open.clear();
            }
        }
        return left;
    }
}
