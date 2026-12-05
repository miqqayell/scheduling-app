package be.store.scheduler.scheduling.cli;

import be.store.scheduler.scheduling.model.Diagnostic;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.ScheduleResult;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.ShiftData;
import be.store.scheduler.scheduling.model.SkillRequirement;
import be.store.scheduler.scheduling.time.Labels;
import be.store.scheduler.scheduling.validation.Violation;

import java.io.PrintStream;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/** Plain-text rendering of a schedule: days × shifts grid, hours per person, diagnostics. */
public final class SchedulePrinter {

    private static final int CELL = 16;
    private static final int LABEL = 26;
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);

    private final PrintStream out;

    public SchedulePrinter(PrintStream out) {
        this.out = out;
    }

    public void print(SchedulingInput input, ScheduleResult result, List<Violation> violations) {
        LocalDate monday = input.shifts().stream().map(ShiftData::date).min(LocalDate::compareTo)
                .map(d -> d.with(DayOfWeek.MONDAY)).orElse(LocalDate.now());

        out.printf("Week %d · %s – %s%n", monday.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR),
                monday.format(DAY_MONTH), monday.plusDays(6).format(DAY_MONTH));
        out.printf("Solver status: %s · %d ms · objective %d%n%n", result.status(), result.durationMs(), result.objectiveValue());

        if (result.hasSchedule()) {
            printGrid(input, result, monday);
            printHours(input, result);
        }
        printDiagnostics(result.diagnostics());

        if (result.hasSchedule()) {
            out.println();
            if (violations.isEmpty()) {
                out.println("Independent check (HardConstraintValidator): all hard rules met ✓");
            } else {
                out.println("Independent check (HardConstraintValidator): " + violations.size() + " problem(s):");
                violations.forEach(v -> out.println("  ✕ " + v.message()));
            }
        }
    }

    private void printGrid(SchedulingInput input, ScheduleResult result, LocalDate monday) {
        Map<String, EmployeeData> employees = input.employeesById();
        Map<String, List<EmployeeData>> staffByShift = new HashMap<>();
        for (ScheduleResult.Assignment a : result.assignments()) {
            staffByShift.computeIfAbsent(a.shiftId(), k -> new ArrayList<>()).add(employees.get(a.employeeId()));
        }

        // Rows = distinct shift shapes (name + times), in start-time order. Columns = Mon..Sun.
        Map<String, Map<LocalDate, ShiftData>> rows = new LinkedHashMap<>();
        input.shifts().stream()
                .sorted(Comparator.comparing((ShiftData s) -> s.start().toLocalTime()).thenComparing(ShiftData::name))
                .forEach(s -> rows.computeIfAbsent(rowKey(s), k -> new HashMap<>()).put(s.date(), s));

        StringBuilder header = new StringBuilder(pad("", LABEL));
        for (int d = 0; d < 7; d++) {
            LocalDate day = monday.plusDays(d);
            header.append(pad(day.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " " + day.getDayOfMonth(), CELL));
        }
        out.println(header);
        out.println("-".repeat(LABEL + 7 * CELL));

        for (Map.Entry<String, Map<LocalDate, ShiftData>> row : rows.entrySet()) {
            ShiftData sample = row.getValue().values().iterator().next();
            List<String> labelLines = List.of(row.getKey(), "needs " + needs(sample));
            int height = Math.max(labelLines.size(), 1 + row.getValue().values().stream()
                    .mapToInt(s -> staffByShift.getOrDefault(s.id(), List.of()).size()).max().orElse(0));

            for (int line = 0; line < height; line++) {
                StringBuilder sb = new StringBuilder(pad(line < labelLines.size() ? labelLines.get(line) : "", LABEL));
                for (int d = 0; d < 7; d++) {
                    ShiftData shift = row.getValue().get(monday.plusDays(d));
                    sb.append(pad(cell(shift, staffByShift, line), CELL));
                }
                out.println(sb);
            }
            out.println();
        }
        out.println("Skill letters: O = open, C = close, $ = cash count, B = bakery");
        out.println();
    }

    private static String cell(ShiftData shift, Map<String, List<EmployeeData>> staffByShift, int line) {
        if (shift == null) {
            return line == 0 ? "·" : "";
        }
        List<EmployeeData> staff = staffByShift.getOrDefault(shift.id(), List.of());
        if (line < staff.size()) {
            EmployeeData e = staff.get(line);
            String letters = skillLetters(e);
            return firstName(e.name()) + (letters.isEmpty() ? "" : " " + letters);
        }
        if (line == staff.size()) {
            return "(" + staff.size() + "/" + shift.minStaff() + "-" + shift.maxStaff() + ")";
        }
        return "";
    }

    private void printHours(SchedulingInput input, ScheduleResult result) {
        Map<String, ShiftData> shifts = input.shiftsById();
        Map<String, Integer> minutes = result.assignments().stream().collect(Collectors.groupingBy(
                ScheduleResult.Assignment::employeeId,
                Collectors.summingInt(a -> shifts.get(a.shiftId()).durationMinutes())));
        Map<String, Long> shiftCount = result.assignments().stream().collect(Collectors.groupingBy(
                ScheduleResult.Assignment::employeeId, Collectors.counting()));

        out.println("Hours per person");
        for (EmployeeData e : input.employees()) {
            int m = minutes.getOrDefault(e.id(), 0) + e.approvedOvertimeMinutes();
            int cap = e.weeklyCapMinutes(input.settings()) + e.approvedOvertimeMinutes();
            String status = !e.active() ? "  (deactivated)" : !e.submitted() ? "  (no availability submitted)" : "";
            String min = e.minMinutesPerWeek() != null ? "  min " + Labels.hours(e.minMinutesPerWeek()) : "";
            String bar = "█".repeat(m / 60) + "░".repeat(Math.max(0, (cap - m) / 60));
            out.printf("  %-10s %-6s %5s / %-5s %s  %d shift(s)%s%s%s%n",
                    firstName(e.name()), skillLetters(e), Labels.hours(m), Labels.hours(cap), bar,
                    shiftCount.getOrDefault(e.id(), 0L), e.coreStaff() ? "  core" : "", min, status);
        }
        out.println();
    }

    private void printDiagnostics(List<Diagnostic> diagnostics) {
        if (diagnostics.isEmpty()) {
            return;
        }
        out.println("Diagnostics");
        for (Diagnostic d : diagnostics) {
            String icon = switch (d.severity()) {
                case ERROR -> "✕";
                case WARNING -> "!";
                case INFO -> "i";
            };
            out.println("  " + icon + " " + d.message());
        }
    }

    private static String rowKey(ShiftData s) {
        return s.name() + " " + s.start().format(HH_MM) + "–" + s.end().format(HH_MM);
    }

    private static String needs(ShiftData s) {
        StringBuilder sb = new StringBuilder(String.valueOf(s.minStaff()));
        for (SkillRequirement r : s.requirements()) {
            sb.append(" · ").append(r.minCount()).append(letter(r.skill()));
        }
        return sb.toString();
    }

    static String skillLetters(EmployeeData e) {
        return e.skills().stream().sorted(Comparator.comparingInt(SchedulePrinter::skillOrder))
                .map(SchedulePrinter::letter).collect(Collectors.joining());
    }

    private static int skillOrder(String skill) {
        return switch (skill) {
            case "OPEN" -> 0;
            case "CLOSE" -> 1;
            case "CASH_COUNT" -> 2;
            case "BAKERY" -> 3;
            default -> 4;
        };
    }

    private static String letter(String skill) {
        return switch (skill) {
            case "OPEN" -> "O";
            case "CLOSE" -> "C";
            case "CASH_COUNT" -> "$";
            case "BAKERY" -> "B";
            default -> skill.substring(0, 1);
        };
    }

    private static String firstName(String name) {
        int space = name.indexOf(' ');
        return space > 0 ? name.substring(0, space) : name;
    }

    private static String pad(String s, int width) {
        return s.length() >= width ? s.substring(0, width - 1) + " " : s + " ".repeat(width - s.length());
    }
}
