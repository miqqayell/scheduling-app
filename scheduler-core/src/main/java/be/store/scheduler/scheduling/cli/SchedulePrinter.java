package be.store.scheduler.scheduling.cli;

import be.store.scheduler.scheduling.model.DayPlan;
import be.store.scheduler.scheduling.model.Diagnostic;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.Gap;
import be.store.scheduler.scheduling.model.ScheduleResult;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.Shift;
import be.store.scheduler.scheduling.time.DayGrid;
import be.store.scheduler.scheduling.time.Labels;
import be.store.scheduler.scheduling.time.Ranges;
import be.store.scheduler.scheduling.validation.Violation;

import java.io.PrintStream;
import java.time.temporal.IsoFields;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class SchedulePrinter {

    private final PrintStream out;

    public SchedulePrinter(PrintStream out) {
        this.out = out;
    }

    public void print(SchedulingInput input, ScheduleResult result, List<Violation> violations) {
        Map<String, EmployeeData> employees = input.employeesById();
        if (!input.days().isEmpty()) {
            DayPlan first = input.days().getFirst();
            out.printf("Week %d · %s%n", first.date().get(IsoFields.WEEK_OF_WEEK_BASED_YEAR), first.date());
        }
        out.printf("Generator: %s in %d ms%n%n", result.status(), result.durationMs());

        if (result.hasSchedule()) {
            for (DayPlan day : input.days()) {
                DayGrid grid = new DayGrid(day, input.settings().slotMinutes());
                out.printf("%s  (open %s)%n", Labels.day(day.date()), Labels.range(day.opensAt(), day.closesAt()));
                for (Shift shift : result.shifts()) {
                    if (shift.date().equals(day.date())) {
                        EmployeeData e = employees.get(shift.employeeId());
                        boolean preferred = Ranges.preferred(e, shift.date(), shift.start(), shift.end());
                        out.printf("  %-12s %-18s %-6s %s%n", Labels.range(shift.start(), shift.end()), e.name(),
                                letters(e), preferred ? "★" : "");
                    }
                }
                out.println("  people per half hour: " + coverageLine(grid, result.shifts()));
                for (Gap gap : result.gaps()) {
                    if (gap.date().equals(day.date())) {
                        out.println("  ✕ " + describe(input, gap));
                    }
                }
                out.println();
            }

            Map<String, Integer> minutes = result.shifts().stream().collect(Collectors.groupingBy(Shift::employeeId,
                    Collectors.summingInt(Shift::minutes)));
            out.println("Hours per person");
            for (EmployeeData e : input.employees()) {
                int m = minutes.getOrDefault(e.id(), 0);
                int cap = e.weeklyCapMinutes(input.settings());
                String status = !e.active() ? " (deactivated)" : !e.submitted() ? " (no availability)" : "";
                out.printf("  %-18s %-5s %6s / %-6s %s%s%n", e.name(), letters(e), Labels.hours(m), Labels.hours(cap),
                        "█".repeat(m / 60), status);
            }
            out.println();
        }

        if (!result.diagnostics().isEmpty()) {
            out.println("Notes");
            for (Diagnostic d : result.diagnostics()) {
                out.println("  " + switch (d.severity()) {
                    case ERROR -> "✕ ";
                    case WARNING -> "! ";
                    case INFO -> "i ";
                } + d.message());
            }
            out.println();
        }
        if (result.hasSchedule()) {
            if (violations.isEmpty()) {
                out.println("Independent check: every personal rule is met ✓"
                        + (result.gaps().isEmpty() ? " and every half hour is covered ✓" : ""));
            } else {
                out.println("Independent check found problems:");
                violations.forEach(v -> out.println("  ✕ " + v.message()));
            }
        }
    }

    public static String describe(SchedulingInput input, Gap gap) {
        String when = Labels.range(gap.start(), gap.end());
        return switch (gap.kind()) {
            case NOT_ENOUGH_PEOPLE -> when + ": needs " + Labels.people(gap.needed()) + ", planned " + gap.planned();
            case MISSING_SKILL -> when + ": nobody who can do " + input.skillName(gap.skill());
            case NO_OPENER -> "nobody who can open (" + input.skillName(gap.skill()) + ") at " + Labels.time(gap.start());
            case NO_CLOSER -> "nobody who can close (" + input.skillName(gap.skill()) + ") at " + Labels.time(gap.end());
        };
    }

    private static String coverageLine(DayGrid grid, List<Shift> shifts) {
        StringBuilder sb = new StringBuilder();
        for (DayGrid.Slot slot : grid.slots()) {
            long planned = shifts.stream().filter(s -> s.date().equals(grid.date()) && s.covers(slot.start(), slot.end())).count();
            sb.append(planned < slot.needed() ? "!" : String.valueOf(Math.min(planned, 9)));
        }
        return sb.toString();
    }

    private static String letters(EmployeeData e) {
        StringBuilder sb = new StringBuilder();
        for (String code : List.of("OPEN", "CLOSE", "CASH_COUNT", "BAKERY")) {
            if (e.skills().contains(code)) {
                sb.append(switch (code) {
                    case "OPEN" -> "O";
                    case "CLOSE" -> "C";
                    case "CASH_COUNT" -> "$";
                    default -> "B";
                });
            }
        }
        return sb.toString();
    }
}
