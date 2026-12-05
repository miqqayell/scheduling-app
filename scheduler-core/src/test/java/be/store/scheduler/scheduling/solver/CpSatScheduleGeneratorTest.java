package be.store.scheduler.scheduling.solver;

import be.store.scheduler.scheduling.io.WeekFileLoader;
import be.store.scheduler.scheduling.model.Diagnostic;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.LockedAssignment;
import be.store.scheduler.scheduling.model.ScheduleResult;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.ShiftData;
import be.store.scheduler.scheduling.model.SolverStatus;
import be.store.scheduler.scheduling.validation.HardConstraintValidator;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static be.store.scheduler.scheduling.TestData.allWeek;
import static be.store.scheduler.scheduling.TestData.employee;
import static be.store.scheduler.scheduling.TestData.inactive;
import static be.store.scheduler.scheduling.TestData.notSubmitted;
import static be.store.scheduler.scheduling.TestData.settings;
import static be.store.scheduler.scheduling.TestData.shift;
import static be.store.scheduler.scheduling.TestData.slot;
import static be.store.scheduler.scheduling.TestData.withMaxHours;
import static be.store.scheduler.scheduling.TestData.withOvertime;
import static org.assertj.core.api.Assertions.assertThat;

class CpSatScheduleGeneratorTest {

    private final ScheduleGenerator generator = new CpSatScheduleGenerator();
    private final HardConstraintValidator validator = new HardConstraintValidator();

    /** Solve and assert the result is a schedule that passes the independent validator. */
    private ScheduleResult solveValid(SchedulingInput input) {
        ScheduleResult result = generator.generate(input);
        assertThat(result.status()).as(result.diagnostics().toString()).isIn(SolverStatus.OPTIMAL, SolverStatus.FEASIBLE);
        assertThat(validator.validate(input, result.assignments())).isEmpty();
        return result;
    }

    private static List<String> staffOn(ScheduleResult result, String shiftId) {
        return result.assignments().stream().filter(a -> a.shiftId().equals(shiftId))
                .map(ScheduleResult.Assignment::employeeId).toList();
    }

    private static Map<String, Integer> minutesPerEmployee(SchedulingInput input, ScheduleResult result) {
        Map<String, ShiftData> shifts = input.shiftsById();
        return result.assignments().stream().collect(Collectors.groupingBy(ScheduleResult.Assignment::employeeId,
                Collectors.summingInt(a -> shifts.get(a.shiftId()).durationMinutes())));
    }

    @Test
    void closingShiftIsNeverStaffedOnlyByPeopleWithoutClose() {
        List<ShiftData> closings = new ArrayList<>();
        for (int d = 0; d < 7; d++) {
            closings.add(shift(d + "-Closing", d, "17:00", "22:00", 2, 3, "CLOSE:1"));
        }
        List<EmployeeData> employees = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            employees.add(employee("student" + i, allWeek()));
        }
        employees.add(employee("closerA", Set.of("CLOSE"), allWeek()));
        employees.add(employee("closerB", Set.of("CLOSE"), allWeek()));
        SchedulingInput input = new SchedulingInput(employees, closings, List.of(), settings());

        ScheduleResult result = solveValid(input);
        for (ShiftData closing : closings) {
            assertThat(staffOn(result, closing.id())).as(closing.id()).anyMatch(id -> id.startsWith("closer"));
        }
    }

    @Test
    void nobodyIsAssignedOutsideAvailabilityOrToOverlappingShifts() {
        ShiftData morning = shift("MON-Morning", 0, "07:00", "13:00", 1, 2);
        ShiftData longDay = shift("MON-Long", 0, "10:00", "18:00", 1, 2);
        ShiftData closing = shift("MON-Closing", 0, "17:00", "22:00", 1, 2);
        SchedulingInput input = new SchedulingInput(List.of(
                employee("early", List.of(slot(0, "07:00", "13:00"))),
                employee("partial", List.of(slot(0, "11:00", "20:00"))), // covers no full shift except... none
                employee("allDay", allWeek()),
                employee("evening", List.of(slot(0, "17:00", "22:00")))),
                List.of(morning, longDay, closing), List.of(), settings());

        ScheduleResult result = solveValid(input);
        assertThat(result.assignments()).noneMatch(a -> a.employeeId().equals("partial"));
        assertThat(staffOn(result, "MON-Long")).containsExactly("allDay");
        assertThat(staffOn(result, "MON-Morning")).containsExactly("early");
    }

    @Test
    void weeklyCapIsNeverExceededAndApprovedOvertimeCounts() {
        List<ShiftData> shifts = new ArrayList<>();
        for (int d = 0; d < 7; d++) {
            shifts.add(shift(d + "-Day", d, "09:00", "13:00", 1, 2)); // 7 × 4 h = 28 h of minimum demand
        }
        EmployeeData eager = withOvertime(employee("eager", allWeek()), 60);
        EmployeeData helper = withMaxHours(employee("helper", allWeek()), 12);
        SchedulingInput input = new SchedulingInput(List.of(eager, helper), shifts, List.of(), settings());

        ScheduleResult result = solveValid(input);
        Map<String, Integer> minutes = minutesPerEmployee(input, result);
        assertThat(minutes.getOrDefault("eager", 0)).isLessThanOrEqualTo(20 * 60 - 60);
        assertThat(minutes.getOrDefault("helper", 0)).isLessThanOrEqualTo(12 * 60);
    }

    @Test
    void weeklyCapMakesWeekInfeasibleWhenDemandIsTooHigh() {
        List<ShiftData> shifts = new ArrayList<>();
        for (int d = 0; d < 6; d++) {
            shifts.add(shift(d + "-Day", d, "09:00", "13:00", 1, 1)); // 24 h needed, one person, cap 20 h
        }
        SchedulingInput input = new SchedulingInput(List.of(employee("only", allWeek())), shifts, List.of(),
                settings().withTimeLimitSeconds(5));
        ScheduleResult result = generator.generate(input);
        assertThat(result.status()).isEqualTo(SolverStatus.INFEASIBLE);
        assertThat(result.diagnostics()).extracting(Diagnostic::code).contains("NO_COMBINATION");
    }

    @Test
    void minimumRestIsRespected() {
        ShiftData mondayClosing = shift("MON-Closing", 0, "17:00", "22:00", 1, 1);
        ShiftData tuesdayMorning = shift("TUE-Morning", 1, "07:00", "13:00", 1, 1);

        SchedulingInput alone = new SchedulingInput(List.of(employee("only", allWeek())),
                List.of(mondayClosing, tuesdayMorning), List.of(), settings());
        assertThat(generator.generate(alone).status()).as("22:00 → 07:00 is only 9 h of rest").isEqualTo(SolverStatus.INFEASIBLE);

        SchedulingInput two = new SchedulingInput(List.of(employee("a", allWeek()), employee("b", allWeek())),
                List.of(mondayClosing, tuesdayMorning), List.of(), settings());
        ScheduleResult result = solveValid(two);
        assertThat(staffOn(result, "MON-Closing")).doesNotContainAnyElementsOf(staffOn(result, "TUE-Morning"));
    }

    @Test
    void lockedAssignmentsAndExclusionsAreKept() {
        ShiftData morning = shift("MON-Morning", 0, "07:00", "13:00", 1, 1);
        ShiftData evening = shift("MON-Closing", 0, "17:00", "22:00", 1, 1);
        EmployeeData favourite = employee("favourite", Set.of(), List.of(
                be.store.scheduler.scheduling.TestData.preferred(0, "07:00", "22:00")));
        EmployeeData other = employee("other", List.of(slot(0, "17:00", "22:00")));
        // "addAnyway" is not available Monday morning at all: a manager's "Add anyway" lock.
        EmployeeData addAnyway = employee("addAnyway", List.of(slot(2, "07:00", "13:00")));

        SchedulingInput input = new SchedulingInput(List.of(favourite, other, addAnyway), List.of(morning, evening),
                List.of(LockedAssignment.assign("addAnyway", "MON-Morning"),
                        LockedAssignment.exclude("favourite", "MON-Closing")),
                settings());

        ScheduleResult result = generator.generate(input);
        assertThat(result.hasSchedule()).isTrue();
        assertThat(staffOn(result, "MON-Morning")).containsExactly("addAnyway");
        assertThat(staffOn(result, "MON-Closing")).containsExactly("other");
        assertThat(result.diagnostics()).extracting(Diagnostic::code).contains("LOCK_OUTSIDE_AVAILABILITY");
        // The only rule the validator may flag is the manager's own "add anyway" choice.
        assertThat(validator.validate(input, result.assignments()))
                .allMatch(v -> v.rule() == be.store.scheduler.scheduling.validation.Violation.Rule.OUTSIDE_AVAILABILITY
                        && v.employeeId().equals("addAnyway"));
    }

    @Test
    void inactiveEmployeesAndNonRespondersAreNeverScheduled() {
        List<ShiftData> shifts = new ArrayList<>();
        for (int d = 0; d < 5; d++) {
            shifts.add(shift(d + "-Morning", d, "07:00", "13:00", 1, 3));
        }
        SchedulingInput input = new SchedulingInput(List.of(
                employee("worker", allWeek()),
                employee("worker2", allWeek()),
                inactive(employee("gone", allWeek())),
                notSubmitted(employee("silent", allWeek()))),
                shifts, List.of(), settings());

        ScheduleResult result = solveValid(input);
        assertThat(result.assignments()).extracting(ScheduleResult.Assignment::employeeId)
                .doesNotContain("gone", "silent");
        assertThat(result.diagnostics()).extracting(Diagnostic::code).contains("NO_AVAILABILITY_SUBMITTED");
    }

    @Test
    void fairnessSpreadsHoursEvenlyWithIdenticalAvailability() {
        List<ShiftData> shifts = new ArrayList<>();
        for (int d = 0; d < 7; d++) {
            shifts.add(shift(d + "-Morning", d, "07:00", "11:00", 1, 1));
            shifts.add(shift(d + "-Evening", d, "18:00", "22:00", 1, 1));
        }
        // 14 shifts × 4 h = 56 h over 4 identical students = 14 h each when fair.
        List<EmployeeData> students = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            students.add(employee("s" + i, allWeek()));
        }
        SchedulingInput input = new SchedulingInput(students, shifts, List.of(), settings());

        ScheduleResult result = solveValid(input);
        IntSummaryStatistics stats = students.stream()
                .mapToInt(s -> minutesPerEmployee(input, result).getOrDefault(s.id(), 0)).summaryStatistics();
        assertThat(stats.getMax() - stats.getMin()).as("spread in minutes").isLessThanOrEqualTo(4 * 60);
    }

    @Test
    void sampleWeekSolvesAndPassesAllHardRules() throws Exception {
        SchedulingInput input = new WeekFileLoader().load(Path.of("sample-data/week-51.json"));
        ScheduleResult result = solveValid(input.withSettings(input.settings().withTimeLimitSeconds(15)));
        assertThat(result.assignments()).extracting(ScheduleResult.Assignment::employeeId).doesNotContain("ruben", "sofie");
    }

    @Test
    void thursdayWithoutCloserIsInfeasibleWithClearMessage() throws Exception {
        SchedulingInput input = new WeekFileLoader().load(Path.of("sample-data/week-51-thursday-no-closer.json"));

        ScheduleResult result = generator.generate(input);

        assertThat(result.status()).isEqualTo(SolverStatus.INFEASIBLE);
        assertThat(result.assignments()).isEmpty();
        // Cash and Bakery are also missing that evening (only the closers have them), so several errors are expected;
        // the CLOSE one must be there, naming the shift and the skill.
        assertThat(result.diagnostics())
                .filteredOn(d -> d.severity() == Diagnostic.Severity.ERROR)
                .allMatch(d -> d.shiftId().equals("THU-Closing"))
                .anySatisfy(d -> {
                    assertThat(d.code()).isEqualTo("MISSING_SKILL");
                    assertThat(d.shiftId()).isEqualTo("THU-Closing");
                    assertThat(d.skill()).isEqualTo("CLOSE");
                    assertThat(d.message()).isEqualTo(
                            "Thursday Closing (17:00–22:00): requires 1 × CLOSE, but nobody with CLOSE is available.");
                });
    }

    @Test
    void notEnoughPeopleIsReportedInPlainLanguage() {
        ShiftData saturdayMorning = shift("SAT-Morning", 5, "07:00", "13:00", 3, 4);
        SchedulingInput input = new SchedulingInput(
                List.of(employee("a", allWeek()), employee("b", allWeek()), employee("c", List.of(slot(5, "09:00", "13:00")))),
                List.of(saturdayMorning), List.of(), settings());

        ScheduleResult result = generator.generate(input);

        assertThat(result.status()).isEqualTo(SolverStatus.INFEASIBLE);
        assertThat(result.diagnostics()).extracting(Diagnostic::message)
                .contains("Saturday Morning (07:00–13:00): needs 3 people, only 2 are available.");
    }
}
