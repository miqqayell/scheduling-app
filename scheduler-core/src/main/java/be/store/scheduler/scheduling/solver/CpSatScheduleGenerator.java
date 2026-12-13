package be.store.scheduler.scheduling.solver;

import be.store.scheduler.scheduling.model.DayPlan;
import be.store.scheduler.scheduling.model.Diagnostic;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.Gap;
import be.store.scheduler.scheduling.model.ScheduleResult;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.Settings;
import be.store.scheduler.scheduling.model.Shift;
import be.store.scheduler.scheduling.model.SolverStatus;
import be.store.scheduler.scheduling.time.DayGrid;
import be.store.scheduler.scheduling.time.Ranges;
import be.store.scheduler.scheduling.validation.CoverageCheck;
import com.google.ortools.Loader;
import com.google.ortools.sat.BoolVar;
import com.google.ortools.sat.CpModel;
import com.google.ortools.sat.CpSolver;
import com.google.ortools.sat.CpSolverStatus;
import com.google.ortools.sat.IntVar;
import com.google.ortools.sat.LinearExpr;
import com.google.ortools.sat.LinearExprBuilder;
import com.google.ortools.sat.Literal;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class CpSatScheduleGenerator implements ScheduleGenerator {

    private static volatile boolean nativeLoaded;

    private final PreChecker preChecker = new PreChecker();

    @Override
    public ScheduleResult generate(SchedulingInput input) {
        long startedAt = System.currentTimeMillis();
        try {
            loadNativeLibraries();
            startedAt = System.currentTimeMillis();
            List<Diagnostic> diagnostics = new ArrayList<>(preChecker.check(input));
            return solve(input, diagnostics, startedAt);
        } catch (RuntimeException | UnsatisfiedLinkError e) {
            return new ScheduleResult(SolverStatus.ERROR, List.of(), List.of(), 0, elapsed(startedAt),
                    List.of(Diagnostic.error("SOLVER_ERROR", null, "The schedule generator failed: " + e.getMessage())));
        }
    }

    private ScheduleResult solve(SchedulingInput input, List<Diagnostic> diagnostics, long startedAt) {
        Settings s = input.settings();
        List<DayPlan> days = new ArrayList<>(input.days());
        days.sort(Comparator.comparing(DayPlan::date));
        List<DayGrid> grids = days.stream().map(d -> new DayGrid(d, s.slotMinutes())).toList();
        List<EmployeeData> employees = input.employees();
        int nE = employees.size();
        int nD = days.size();

        CpModel model = new CpModel();
        BoolVar[][][] w = new BoolVar[nE][nD][];
        BoolVar[][] works = new BoolVar[nE][nD];
        LinearExpr[][] dayMinutes = new LinearExpr[nE][nD];
        LinearExprBuilder objective = LinearExpr.newBuilder();
        Settings.Weights weights = s.weights();

        for (int i = 0; i < nE; i++) {
            EmployeeData emp = employees.get(i);
            for (int j = 0; j < nD; j++) {
                DayGrid grid = grids.get(j);
                w[i][j] = new BoolVar[grid.size()];
                if (!emp.active()) {
                    continue;
                }
                Optional<Shift> lock = input.lockedFor(emp.id(), grid.date());
                if (lock.isPresent()) {
                    Shift fixed = lock.get();
                    for (DayGrid.Slot slot : grid.slots()) {
                        if (fixed.covers(slot.start(), slot.end())) {
                            BoolVar v = model.newBoolVar("w_" + i + "_" + j + "_" + slot.index());
                            model.addEquality(v, 1);
                            w[i][j][slot.index()] = v;
                        }
                    }
                    works[i][j] = model.newBoolVar("works_" + i + "_" + j);
                    model.addEquality(works[i][j], 1);
                    dayMinutes[i][j] = LinearExpr.constant(fixed.minutes());
                    continue;
                }
                List<Ranges.Range> usable = emp.isSchedulable() && !input.isOff(emp.id(), grid.date())
                        ? Ranges.usable(emp, grid.day(), s.minShiftMinutes()) : List.of();
                List<Integer> vars = new ArrayList<>();
                for (DayGrid.Slot slot : grid.slots()) {
                    if (usable.stream().anyMatch(r -> r.contains(slot.start(), slot.end()))) {
                        BoolVar v = model.newBoolVar("w_" + i + "_" + j + "_" + slot.index());
                        w[i][j][slot.index()] = v;
                        vars.add(slot.index());
                    }
                }
                if (vars.isEmpty()) {
                    continue;
                }

                BoolVar worksDay = model.newBoolVar("works_" + i + "_" + j);
                works[i][j] = worksDay;
                LinearExprBuilder minutes = LinearExpr.newBuilder();
                LinearExprBuilder worksMinusCount = LinearExpr.newBuilder().add(worksDay);
                LinearExprBuilder starts = LinearExpr.newBuilder();
                for (int t : vars) {
                    BoolVar v = w[i][j][t];
                    model.addImplication(v, worksDay);
                    worksMinusCount.addTerm(v, -1);
                    minutes.addTerm(v, grid.slots().get(t).minutes());
                    BoolVar start = model.newBoolVar("start_" + i + "_" + j + "_" + t);
                    LinearExprBuilder startRule = LinearExpr.newBuilder().add(start).addTerm(v, -1);
                    if (t > 0 && w[i][j][t - 1] != null) {
                        startRule.add(w[i][j][t - 1]);
                    }
                    model.addGreaterOrEqual(startRule, 0);
                    starts.add(start);
                }
                model.addLessOrEqual(starts, 1);
                model.addLessOrEqual(worksMinusCount, 0);
                LinearExpr minutesExpr = minutes.build();
                dayMinutes[i][j] = minutesExpr;
                int dayCap = Math.min(s.maxShiftMinutes(), s.maxMinutesPerDay());
                model.addGreaterOrEqual(LinearExpr.newBuilder().add(minutesExpr).addTerm(worksDay, -s.minShiftMinutes()), 0);
                model.addLessOrEqual(LinearExpr.newBuilder().add(minutesExpr).addTerm(worksDay, -dayCap), 0);
                if (s.usualMinShiftMinutes() > s.minShiftMinutes()) {
                    IntVar tooShort = model.newIntVar(0, s.usualMinShiftMinutes(), "short_" + i + "_" + j);
                    model.addGreaterOrEqual(LinearExpr.newBuilder().add(tooShort).add(minutesExpr)
                            .addTerm(worksDay, -s.usualMinShiftMinutes()), 0);
                    objective.addTerm(tooShort, weights.shortShift());
                }
                if (s.usualMaxShiftMinutes() < dayCap) {
                    IntVar tooLong = model.newIntVar(0, dayCap, "long_" + i + "_" + j);
                    LinearExprBuilder longRule = LinearExpr.newBuilder().add(tooLong).addTerm(worksDay, s.usualMaxShiftMinutes());
                    for (int t : vars) {
                        longRule.addTerm(w[i][j][t], -grid.slots().get(t).minutes());
                    }
                    model.addGreaterOrEqual(longRule, 0);
                    objective.addTerm(tooLong, weights.longShift());
                }
            }
        }

        for (int j = 0; j < nD; j++) {
            DayGrid grid = grids.get(j);
            DayPlan day = grid.day();
            for (DayGrid.Slot slot : grid.slots()) {
                LinearExprBuilder people = LinearExpr.newBuilder();
                LinearExprBuilder overMinusPeople = LinearExpr.newBuilder();
                int candidates = 0;
                for (int i = 0; i < nE; i++) {
                    if (w[i][j][slot.index()] != null) {
                        people.add(w[i][j][slot.index()]);
                        overMinusPeople.addTerm(w[i][j][slot.index()], -1);
                        candidates++;
                    }
                }
                LinearExpr peopleExpr = people.build();
                if (slot.needed() > 0) {
                    IntVar uncovered = model.newIntVar(0, slot.needed(), "uncovered_" + j + "_" + slot.index());
                    model.addGreaterOrEqual(LinearExpr.newBuilder().add(peopleExpr).add(uncovered), slot.needed());
                    objective.addTerm(uncovered, (long) weights.uncovered() * slot.minutes());
                }
                if (candidates > slot.needed()) {
                    IntVar over = model.newIntVar(0, candidates, "over_" + j + "_" + slot.index());
                    model.addGreaterOrEqual(overMinusPeople.add(over), -slot.needed());
                    objective.addTerm(over, (long) weights.overstaffed() * slot.minutes());
                }
            }
            for (DayGrid.Slot slot : grid.slots()) {
                for (String skill : slot.skills()) {
                    skillAtSlot(model, objective, employees, w, j, slot, skill, (long) weights.uncovered() * slot.minutes());
                }
            }
            skillAtSlot(model, objective, employees, w, j, grid.first(), day.openingSkill(), weights.uncovered() * 60L);
            skillAtSlot(model, objective, employees, w, j, grid.last(), day.closingSkill(), weights.uncovered() * 60L);
        }

        Map<String, Integer> fairShare = FairShare.targets(input);
        for (int i = 0; i < nE; i++) {
            EmployeeData emp = employees.get(i);
            LinearExprBuilder week = LinearExpr.newBuilder();
            boolean any = false;
            for (int j = 0; j < nD; j++) {
                if (dayMinutes[i][j] != null) {
                    week.add(dayMinutes[i][j]);
                    any = true;
                }
            }
            if (!any) {
                continue;
            }
            int fixedMinutes = input.locked().stream().filter(l -> l.employeeId().equals(emp.id()))
                    .mapToInt(Shift::minutes).sum();
            int cap = Math.max(emp.weeklyCapMinutes(s), fixedMinutes);
            LinearExpr weekExpr = week.build();
            model.addLessOrEqual(weekExpr, cap);
            IntVar total = model.newIntVar(0, Math.max(cap, 0), "minutes_" + i);
            model.addEquality(total, weekExpr);

            if (emp.minMinutesPerWeek() != null && emp.minMinutesPerWeek() > 0) {
                int min = Math.min(emp.minMinutesPerWeek(), cap);
                IntVar shortfall = model.newIntVar(0, min, "shortfall_" + i);
                model.addGreaterOrEqual(LinearExpr.newBuilder().add(shortfall).add(total), min);
                objective.addTerm(shortfall, weights.minHoursShortfall());
            }
            int target = Math.min(fairShare.getOrDefault(emp.id(), 0), cap);
            IntVar deviation = model.newIntVar(0, Math.max(cap, target), "deviation_" + i);
            model.addGreaterOrEqual(LinearExpr.newBuilder().add(deviation).add(total), target);
            model.addGreaterOrEqual(LinearExpr.newBuilder().add(deviation).addTerm(total, -1), -target);
            objective.addTerm(deviation, weights.fairnessDeviation());

            for (int j = 0; j < nD; j++) {
                DayGrid grid = grids.get(j);
                for (DayGrid.Slot slot : grid.slots()) {
                    BoolVar v = w[i][j][slot.index()];
                    if (v != null && Ranges.preferred(emp, grid.date(), slot.start(), slot.end())) {
                        objective.addTerm(v, -(long) weights.preferredSlot() * slot.minutes());
                    }
                }
            }

            for (int j = 0; j + 1 < nD; j++) {
                LocalDate d1 = grids.get(j).date();
                LocalDate d2 = grids.get(j + 1).date();
                if (!d1.plusDays(1).equals(d2)) {
                    continue;
                }
                Optional<Shift> before = input.lockedFor(emp.id(), d1);
                Optional<Shift> after = input.lockedFor(emp.id(), d2);
                if (before.isPresent() && after.isPresent()) {
                    continue;
                }
                if (before.isPresent()) {
                    for (DayGrid.Slot b : grids.get(j + 1).slots()) {
                        if (w[i][j + 1][b.index()] != null && Duration.between(d1.atTime(before.get().end()),
                                d2.atTime(b.start())).toMinutes() < s.minRestMinutes()) {
                            model.addEquality(w[i][j + 1][b.index()], 0);
                        }
                    }
                    continue;
                }
                if (after.isPresent()) {
                    for (DayGrid.Slot a : grids.get(j).slots()) {
                        if (w[i][j][a.index()] != null && Duration.between(d1.atTime(a.end()),
                                d2.atTime(after.get().start())).toMinutes() < s.minRestMinutes()) {
                            model.addEquality(w[i][j][a.index()], 0);
                        }
                    }
                    continue;
                }
                for (DayGrid.Slot a : grids.get(j).slots()) {
                    BoolVar va = w[i][j][a.index()];
                    if (va == null) {
                        continue;
                    }
                    for (DayGrid.Slot b : grids.get(j + 1).slots()) {
                        BoolVar vb = w[i][j + 1][b.index()];
                        if (vb == null) {
                            continue;
                        }
                        long rest = Duration.between(d1.atTime(a.end()), d2.atTime(b.start())).toMinutes();
                        if (rest < s.minRestMinutes()) {
                            model.addAtMostOne(new Literal[]{va, vb});
                        }
                    }
                }
            }

            addMaxConsecutiveDays(model, input, emp.id(), grids, works[i], s.maxConsecutiveDays());
        }

        model.minimize(objective);
        CpSolver solver = new CpSolver();
        solver.getParameters()
                .setMaxTimeInSeconds(s.solverTimeLimitSeconds())
                .setRelativeGapLimit(0.01)
                .setNumWorkers(s.numSearchWorkers() > 0 ? s.numSearchWorkers() : Runtime.getRuntime().availableProcessors());
        CpSolverStatus status = solver.solve(model);

        SolverStatus mapped = switch (status) {
            case OPTIMAL -> SolverStatus.OPTIMAL;
            case FEASIBLE -> SolverStatus.FEASIBLE;
            case INFEASIBLE -> SolverStatus.INFEASIBLE;
            case UNKNOWN -> SolverStatus.TIMEOUT;
            default -> SolverStatus.ERROR;
        };

        if (mapped != SolverStatus.OPTIMAL && mapped != SolverStatus.FEASIBLE) {
            diagnostics.add(Diagnostic.error(mapped.name(), null, switch (mapped) {
                case INFEASIBLE -> "The shifts fixed by hand break a rule together (rest, weekly hours or days in a row). Remove or change one of them.";
                case TIMEOUT -> "No schedule was found within " + s.solverTimeLimitSeconds() + " s. Try a longer time limit.";
                default -> "The schedule generator returned status " + status + ".";
            }));
            return new ScheduleResult(mapped, List.of(), List.of(), 0, elapsed(startedAt), diagnostics);
        }

        List<Shift> shifts = new ArrayList<>();
        for (int i = 0; i < nE; i++) {
            EmployeeData emp = employees.get(i);
            for (int j = 0; j < nD; j++) {
                DayGrid grid = grids.get(j);
                Optional<Shift> lock = input.lockedFor(emp.id(), grid.date());
                if (lock.isPresent() && emp.active()) {
                    shifts.add(lock.get());
                    continue;
                }
                Integer first = null;
                Integer last = null;
                for (DayGrid.Slot slot : grid.slots()) {
                    BoolVar v = w[i][j][slot.index()];
                    if (v != null && solver.booleanValue(v)) {
                        first = first == null ? slot.index() : first;
                        last = slot.index();
                    }
                }
                if (first != null) {
                    shifts.add(new Shift(emp.id(), grid.date(), grid.slots().get(first).start(), grid.slots().get(last).end()));
                }
            }
        }
        shifts.sort(Comparator.comparing(Shift::date).thenComparing(Shift::start).thenComparing(Shift::employeeId));
        List<Gap> gaps = CoverageCheck.gaps(input, shifts);
        return new ScheduleResult(mapped, shifts, gaps, Math.round(solver.objectiveValue()), elapsed(startedAt), diagnostics);
    }

    private static void skillAtSlot(CpModel model, LinearExprBuilder objective, List<EmployeeData> employees,
                                    BoolVar[][][] w, int j, DayGrid.Slot slot, String skill, long cost) {
        if (skill == null || slot.needed() == 0) {
            return;
        }
        LinearExprBuilder skilled = LinearExpr.newBuilder();
        for (int i = 0; i < employees.size(); i++) {
            if (w[i][j][slot.index()] != null && employees.get(i).hasSkill(skill)) {
                skilled.add(w[i][j][slot.index()]);
            }
        }
        BoolVar missing = model.newBoolVar("missing_" + skill + "_" + j + "_" + slot.index());
        model.addGreaterOrEqual(skilled.add(missing), 1);
        objective.addTerm(missing, cost);
    }

    private static void addMaxConsecutiveDays(CpModel model, SchedulingInput input, String employeeId,
                                              List<DayGrid> grids, BoolVar[] works, int max) {
        if (max <= 0 || grids.isEmpty()) {
            return;
        }
        Map<LocalDate, BoolVar> byDate = new HashMap<>();
        for (int j = 0; j < grids.size(); j++) {
            if (works[j] != null) {
                byDate.put(grids.get(j).date(), works[j]);
            }
        }
        LocalDate first = grids.getFirst().date();
        LocalDate last = grids.getLast().date();
        for (LocalDate start = first; !start.plusDays(max).isAfter(last); start = start.plusDays(1)) {
            LinearExprBuilder window = LinearExpr.newBuilder();
            int count = 0;
            int fixed = 0;
            for (int k = 0; k <= max; k++) {
                if (input.lockedFor(employeeId, start.plusDays(k)).isPresent()) {
                    fixed++;
                }
                BoolVar v = byDate.get(start.plusDays(k));
                if (v != null) {
                    window.add(v);
                    count++;
                }
            }
            if (count > max) {
                model.addLessOrEqual(window, Math.max(max, fixed));
            }
        }
    }

    private static long elapsed(long startedAt) {
        return System.currentTimeMillis() - startedAt;
    }

    private static void loadNativeLibraries() {
        if (!nativeLoaded) {
            synchronized (CpSatScheduleGenerator.class) {
                if (!nativeLoaded) {
                    Loader.loadNativeLibraries();
                    nativeLoaded = true;
                }
            }
        }
    }
}
