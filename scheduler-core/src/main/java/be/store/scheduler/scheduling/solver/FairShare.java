package be.store.scheduler.scheduling.solver;

import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.ShiftData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Computes a target number of minutes per employee, used by the fairness term of the objective.
 *
 * <p>The work to hand out is the minimum staffing of every shift. Core staff are served first (they get
 * preference for hours), then the rest is spread evenly over everyone else ("water-filling"): each person
 * gets the same level L, except people who cannot reach L (low cap or little availability), who get
 * everything they can take.
 */
final class FairShare {

    private FairShare() {
    }

    static Map<String, Integer> targets(SchedulingInput input) {
        long demand = input.shifts().stream().mapToLong(s -> (long) s.minStaff() * s.durationMinutes()).sum();

        Map<String, Integer> potential = new HashMap<>();
        List<EmployeeData> core = new ArrayList<>();
        List<EmployeeData> others = new ArrayList<>();
        for (EmployeeData e : input.employees()) {
            potential.put(e.id(), potentialMinutes(input, e));
            (e.coreStaff() ? core : others).add(e);
        }

        Map<String, Integer> targets = new HashMap<>();
        long remaining = waterFill(core, potential, demand, targets);
        waterFill(others, potential, remaining, targets);
        return targets;
    }

    /** Most minutes this employee could work this week, ignoring everyone else. Approximate on purpose. */
    static int potentialMinutes(SchedulingInput input, EmployeeData e) {
        Map<java.time.LocalDate, Integer> perDay = new TreeMap<>();
        for (ShiftData s : input.shifts()) {
            if (Eligibility.needsVariable(input, e, s)) {
                perDay.merge(s.date(), s.durationMinutes(), Integer::sum);
            }
        }
        int total = perDay.values().stream()
                .mapToInt(m -> Math.min(m, input.settings().maxMinutesPerDay()))
                .sum();
        return Math.min(total, e.weeklyCapMinutes(input.settings()));
    }

    /** Hands out up to {@code amount} minutes evenly over the group; returns what could not be handed out. */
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
