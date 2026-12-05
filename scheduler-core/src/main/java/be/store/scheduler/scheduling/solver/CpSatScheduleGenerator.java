package be.store.scheduler.scheduling.solver;

import be.store.scheduler.scheduling.model.Diagnostic;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.ScheduleResult;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.Settings;
import be.store.scheduler.scheduling.model.ShiftData;
import be.store.scheduler.scheduling.model.SkillRequirement;
import be.store.scheduler.scheduling.model.SolverStatus;
import be.store.scheduler.scheduling.precheck.PreChecker;
import be.store.scheduler.scheduling.time.TimeRanges;
import com.google.ortools.Loader;
import com.google.ortools.sat.BoolVar;
import com.google.ortools.sat.CpModel;
import com.google.ortools.sat.CpSolver;
import com.google.ortools.sat.CpSolverStatus;
import com.google.ortools.sat.IntVar;
import com.google.ortools.sat.LinearArgument;
import com.google.ortools.sat.LinearExpr;
import com.google.ortools.sat.LinearExprBuilder;
import com.google.ortools.sat.Literal;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Weekly scheduler on Google OR-Tools CP-SAT.
 *
 * <h2>Variables</h2>
 * {@code x[e][s]} = 1 if employee e works shift s. The variable only exists when e is available for the
 * <em>whole</em> shift (or the manager locked e onto s). No variable = the solver cannot pick that pair,
 * which is how availability (hard rule 1) is guaranteed.
 *
 * <h2>Hard constraints</h2>
 * staffing min/max, skill coverage, no overlap, weekly cap (minus approved overtime), max minutes and
 * shifts per day, minimum rest between days, max consecutive days, locks, inactive / non-responders excluded.
 *
 * <h2>Objective (minimised)</h2>
 * {@code w.minHoursShortfall × shortfall + w.fairnessDeviation × |hours − fair share| − w.preferredSlot × preferred minutes}.
 */
public final class CpSatScheduleGenerator implements ScheduleGenerator {

    private static volatile boolean nativeLoaded;

    private final PreChecker preChecker = new PreChecker();

    @Override
    public ScheduleResult generate(SchedulingInput input) {
        long startedAt = System.currentTimeMillis();
        try {
            loadNativeLibraries(); // one-off per JVM; done before timing so durationMs is solver time only
            startedAt = System.currentTimeMillis();
            List<Diagnostic> diagnostics = new ArrayList<>(preChecker.check(input));
            boolean preCheckFailed = diagnostics.stream().anyMatch(d -> d.severity() == Diagnostic.Severity.ERROR);
            if (preCheckFailed) {
                return new ScheduleResult(SolverStatus.INFEASIBLE, List.of(), 0, elapsed(startedAt), diagnostics);
            }
            return solve(input, diagnostics, startedAt);
        } catch (RuntimeException | UnsatisfiedLinkError e) {
            return new ScheduleResult(SolverStatus.ERROR, List.of(), 0, elapsed(startedAt),
                    List.of(Diagnostic.error("SOLVER_ERROR", null, null, "The solver failed: " + e.getMessage())));
        }
    }

    private ScheduleResult solve(SchedulingInput input, List<Diagnostic> diagnostics, long startedAt) {
        List<EmployeeData> employees = input.employees();
        List<ShiftData> shifts = input.shifts();
        Settings settings = input.settings();
        int nE = employees.size();
        int nS = shifts.size();

        CpModel model = new CpModel();
        BoolVar[][] x = new BoolVar[nE][nS];
        for (int e = 0; e < nE; e++) {
            EmployeeData emp = employees.get(e);
            for (int s = 0; s < nS; s++) {
                ShiftData shift = shifts.get(s);
                if (Eligibility.needsVariable(input, emp, shift)) {
                    x[e][s] = model.newBoolVar("x_" + emp.id() + "_" + shift.id());
                    // Hard rule 9: locked assignments are fixed to 1. (Exclusions simply get no variable.)
                    if (input.isLockedIn(emp.id(), shift.id())) {
                        model.addEquality(x[e][s], 1);
                    }
                }
            }
        }

        for (int s = 0; s < nS; s++) {
            ShiftData shift = shifts.get(s);
            List<BoolVar> onShift = new ArrayList<>();
            for (int e = 0; e < nE; e++) {
                if (x[e][s] != null) {
                    onShift.add(x[e][s]);
                }
            }
            // Hard rule 2: minStaff <= people on shift <= maxStaff.
            model.addLinearConstraint(sum(onShift), shift.minStaff(), shift.maxStaff());

            // Hard rule 3: for each required skill, at least minCount people with that skill.
            // This is what guarantees nobody without CLOSE is ever alone on a closing shift.
            for (SkillRequirement req : shift.requirements()) {
                List<BoolVar> skilled = new ArrayList<>();
                for (int e = 0; e < nE; e++) {
                    if (x[e][s] != null && employees.get(e).hasSkill(req.skill())) {
                        skilled.add(x[e][s]);
                    }
                }
                model.addGreaterOrEqual(sum(skilled), req.minCount());
            }
        }

        List<LocalDate> days = calendarDays(shifts);
        LinearExprBuilder objective = LinearExpr.newBuilder();
        Map<String, Integer> fairShare = FairShare.targets(input);
        Settings.Weights w = settings.weights();

        for (int e = 0; e < nE; e++) {
            EmployeeData emp = employees.get(e);
            List<Integer> mine = new ArrayList<>();
            for (int s = 0; s < nS; s++) {
                if (x[e][s] != null) {
                    mine.add(s);
                }
            }

            // Hard rules 4 + 7: no two overlapping shifts, and minimum rest between shifts on different days.
            for (int i = 0; i < mine.size(); i++) {
                for (int j = i + 1; j < mine.size(); j++) {
                    ShiftData a = shifts.get(mine.get(i));
                    ShiftData b = shifts.get(mine.get(j));
                    if (TimeRanges.overlap(a, b) || TimeRanges.violatesRest(a, b, settings.minRestMinutes())) {
                        model.addAtMostOne(new Literal[]{x[e][mine.get(i)], x[e][mine.get(j)]});
                    }
                }
            }

            // Hard rule 5: weekly minutes <= personal cap (default 20 h) minus approved overtime.
            LinearExpr weekMinutes = minutes(x[e], shifts, mine);
            model.addLessOrEqual(weekMinutes, emp.weeklyCapMinutes(settings));

            // Hard rules 6 + 8: daily limits and max consecutive working days.
            Map<LocalDate, List<Integer>> byDay = new TreeMap<>();
            for (int s : mine) {
                byDay.computeIfAbsent(shifts.get(s).date(), d -> new ArrayList<>()).add(s);
            }
            Map<LocalDate, BoolVar> worksDay = new TreeMap<>();
            for (Map.Entry<LocalDate, List<Integer>> day : byDay.entrySet()) {
                List<Integer> dayShifts = day.getValue();
                model.addLessOrEqual(minutes(x[e], shifts, dayShifts), settings.maxMinutesPerDay());
                List<BoolVar> dayLits = new ArrayList<>();
                for (int s : dayShifts) {
                    dayLits.add(x[e][s]);
                }
                model.addLessOrEqual(sum(dayLits), settings.maxShiftsPerDay());

                BoolVar works = model.newBoolVar("works_" + emp.id() + "_" + day.getKey());
                LinearExprBuilder worksMinusShifts = LinearExpr.newBuilder().add(works);
                for (BoolVar lit : dayLits) {
                    model.addImplication(lit, works);
                    worksMinusShifts.addTerm(lit, -1);
                }
                // works <= number of shifts that day, so works = 1 exactly when at least one shift is worked.
                model.addLessOrEqual(worksMinusShifts, 0);
                worksDay.put(day.getKey(), works);
            }
            addMaxConsecutiveDays(model, days, worksDay, settings.maxConsecutiveDays());

            // Soft goals.
            int weekCap = emp.weeklyCapMinutes(settings);
            IntVar hours = model.newIntVar(0, weekCap, "minutes_" + emp.id());
            model.addEquality(hours, weekMinutes);

            if (emp.minMinutesPerWeek() != null && emp.minMinutesPerWeek() > 0) {
                int min = emp.minMinutesPerWeek();
                IntVar shortfall = model.newIntVar(0, min, "shortfall_" + emp.id());
                model.addGreaterOrEqual(LinearExpr.newBuilder().add(shortfall).add(hours), min);
                objective.addTerm(shortfall, w.minHoursShortfall());
            }

            int target = fairShare.getOrDefault(emp.id(), 0);
            IntVar deviation = model.newIntVar(0, Math.max(weekCap, target), "deviation_" + emp.id());
            model.addGreaterOrEqual(LinearExpr.newBuilder().add(deviation).add(hours), target);
            model.addGreaterOrEqual(LinearExpr.newBuilder().add(deviation).addTerm(hours, -1), -target);
            objective.addTerm(deviation, w.fairnessDeviation());

            for (int s : mine) {
                if (TimeRanges.coveredByPreferred(emp.availability(), shifts.get(s))) {
                    objective.addTerm(x[e][s], -(long) w.preferredSlot() * shifts.get(s).durationMinutes());
                }
            }
        }
        model.minimize(objective);

        CpSolver solver = new CpSolver();
        solver.getParameters()
                .setMaxTimeInSeconds(settings.solverTimeLimitSeconds())
                .setNumWorkers(settings.numSearchWorkers() > 0
                        ? settings.numSearchWorkers()
                        : Runtime.getRuntime().availableProcessors());
        CpSolverStatus status = solver.solve(model);

        SolverStatus mapped = switch (status) {
            case OPTIMAL -> SolverStatus.OPTIMAL;
            case FEASIBLE -> SolverStatus.FEASIBLE;
            case INFEASIBLE -> SolverStatus.INFEASIBLE;
            case UNKNOWN -> SolverStatus.TIMEOUT;
            default -> SolverStatus.ERROR;
        };

        List<ScheduleResult.Assignment> assignments = new ArrayList<>();
        long objectiveValue = 0;
        if (mapped == SolverStatus.OPTIMAL || mapped == SolverStatus.FEASIBLE) {
            objectiveValue = Math.round(solver.objectiveValue());
            for (int e = 0; e < nE; e++) {
                for (int s = 0; s < nS; s++) {
                    if (x[e][s] != null && solver.booleanValue(x[e][s])) {
                        assignments.add(new ScheduleResult.Assignment(employees.get(e).id(), shifts.get(s).id()));
                    }
                }
            }
        } else if (mapped == SolverStatus.INFEASIBLE) {
            diagnostics.add(Diagnostic.error("NO_COMBINATION", null, null,
                    "Every shift has enough available people on paper, but no schedule meets all rules at the same time "
                            + "(weekly hours, rest, days in a row, shifts per day and locked shifts together). "
                            + "Ask more people to add availability or relax a rule."));
        } else if (mapped == SolverStatus.TIMEOUT) {
            diagnostics.add(Diagnostic.error("TIMEOUT", null, null,
                    "No schedule was found within " + settings.solverTimeLimitSeconds() + " s. Try a longer time limit."));
        } else {
            diagnostics.add(Diagnostic.error("SOLVER_ERROR", null, null, "The solver returned status " + status + "."));
        }
        return new ScheduleResult(mapped, assignments, objectiveValue, elapsed(startedAt), diagnostics);
    }

    /** In every window of (max + 1) calendar days, the employee works at most {@code max} of them. */
    private static void addMaxConsecutiveDays(CpModel model, List<LocalDate> days, Map<LocalDate, BoolVar> worksDay, int max) {
        if (max <= 0 || days.size() <= max) {
            return;
        }
        for (int start = 0; start + max < days.size(); start++) {
            List<BoolVar> window = new ArrayList<>();
            for (int d = start; d <= start + max; d++) {
                BoolVar works = worksDay.get(days.get(d));
                if (works != null) {
                    window.add(works);
                }
            }
            if (window.size() > max) {
                model.addLessOrEqual(sum(window), max);
            }
        }
    }

    /** All calendar days from the first to the last shift, including days without shifts. */
    private static List<LocalDate> calendarDays(List<ShiftData> shifts) {
        TreeSet<LocalDate> dates = new TreeSet<>();
        shifts.forEach(s -> dates.add(s.date()));
        List<LocalDate> days = new ArrayList<>();
        if (dates.isEmpty()) {
            return days;
        }
        for (LocalDate d = dates.first(); !d.isAfter(dates.last()); d = d.plusDays(1)) {
            days.add(d);
        }
        return days;
    }

    private static LinearExpr sum(List<BoolVar> literals) {
        LinearExprBuilder b = LinearExpr.newBuilder();
        for (BoolVar lit : literals) {
            b.add(lit);
        }
        return b.build();
    }

    private static LinearExpr minutes(BoolVar[] row, List<ShiftData> shifts, List<Integer> indices) {
        LinearArgument[] vars = new LinearArgument[indices.size()];
        long[] coeffs = new long[indices.size()];
        for (int i = 0; i < indices.size(); i++) {
            vars[i] = row[indices.get(i)];
            coeffs[i] = shifts.get(indices.get(i)).durationMinutes();
        }
        return LinearExpr.weightedSum(vars, coeffs);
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
