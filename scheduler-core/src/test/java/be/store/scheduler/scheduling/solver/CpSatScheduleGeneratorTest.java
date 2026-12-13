package be.store.scheduler.scheduling.solver;

import be.store.scheduler.scheduling.io.WeekFiles;
import be.store.scheduler.scheduling.model.DayOff;
import be.store.scheduler.scheduling.model.DayPlan;
import be.store.scheduler.scheduling.model.Diagnostic;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.Gap;
import be.store.scheduler.scheduling.model.ScheduleResult;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.Shift;
import be.store.scheduler.scheduling.model.SolverStatus;
import be.store.scheduler.scheduling.validation.CoverageCheck;
import be.store.scheduler.scheduling.validation.HardConstraintValidator;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static be.store.scheduler.scheduling.TestData.MONDAY;
import static be.store.scheduler.scheduling.TestData.allWeek;
import static be.store.scheduler.scheduling.TestData.day;
import static be.store.scheduler.scheduling.TestData.dayWithoutSkills;
import static be.store.scheduler.scheduling.TestData.input;
import static be.store.scheduler.scheduling.TestData.notSubmitted;
import static be.store.scheduler.scheduling.TestData.person;
import static be.store.scheduler.scheduling.TestData.preferred;
import static be.store.scheduler.scheduling.TestData.shift;
import static be.store.scheduler.scheduling.TestData.slot;
import static be.store.scheduler.scheduling.TestData.t;
import static be.store.scheduler.scheduling.TestData.withMaxHours;
import static be.store.scheduler.scheduling.TestData.withOvertime;
import static org.assertj.core.api.Assertions.assertThat;

class CpSatScheduleGeneratorTest {

    private final ScheduleGenerator generator = new CpSatScheduleGenerator();
    private final HardConstraintValidator validator = new HardConstraintValidator();

    private ScheduleResult solveValid(SchedulingInput input) {
        ScheduleResult result = generator.generate(input);
        assertThat(result.status()).as(result.diagnostics().toString()).isIn(SolverStatus.OPTIMAL, SolverStatus.FEASIBLE);
        assertThat(validator.validate(input, result.shifts())).isEmpty();
        assertThat(result.gaps()).isEqualTo(CoverageCheck.gaps(input, result.shifts()));
        return result;
    }

    private static Map<String, Integer> minutes(ScheduleResult result) {
        return result.shifts().stream().collect(Collectors.groupingBy(Shift::employeeId, Collectors.summingInt(Shift::minutes)));
    }

    @Test
    void demoWeekIsFullyCoveredWithOpenersAndClosers() throws Exception {
        SchedulingInput input = new WeekFiles().load(Path.of("sample-data/week-51.json"));
        ScheduleResult result = solveValid(input.withSettings(input.settings().withTimeLimitSeconds(8)));

        assertThat(result.gaps()).isEmpty();
        assertThat(result.shifts()).extracting(Shift::employeeId).doesNotContain("ruben", "sofie");
        assertThat(result.shifts()).allSatisfy(s -> assertThat(s.minutes()).isBetween(180, 510));
    }

    private static DayPlan bakeryDay(int index, int people) {
        return new DayPlan(MONDAY.plusDays(index), t("08:00"), t("18:00"), List.of(
                new DayPlan.CoverageNeed(t("08:00"), t("18:00"), 1),
                new DayPlan.CoverageNeed(t("08:00"), t("13:00"), people, "BAKERY")), null, null);
    }

    @Test
    void someoneWithTheNeededSkillIsThereDuringThoseTimes() {
        SchedulingInput input = input(List.of(bakeryDay(0, 2)), List.of(
                person("till1", Set.of(), List.of(preferred(0, "08:00", "18:00"))),
                person("till2", Set.of(), List.of(preferred(0, "08:00", "18:00"))),
                person("baker", Set.of("BAKERY"), List.of(slot(0, "08:00", "18:00")))));

        ScheduleResult result = solveValid(input);

        assertThat(result.gaps()).isEmpty();
        assertThat(result.shifts()).anySatisfy(s -> {
            assertThat(s.employeeId()).isEqualTo("baker");
            assertThat(s.covers(t("08:00"), t("13:00"))).isTrue();
        });
        assertThat(result.shifts().stream().filter(s -> s.covers(t("08:00"), t("13:00")))).hasSizeGreaterThanOrEqualTo(2);
    }

    @Test
    void aMissingSkillIsReportedAsOneGap() {
        SchedulingInput input = input(List.of(bakeryDay(0, 1)), List.of(
                person("till", Set.of(), List.of(slot(0, "08:00", "13:00"))),
                person("late", Set.of(), List.of(slot(0, "13:00", "18:00")))));

        ScheduleResult result = solveValid(input);

        assertThat(result.gaps()).singleElement().satisfies(g -> {
            assertThat(g.kind()).isEqualTo(Gap.Kind.MISSING_SKILL);
            assertThat(g.start()).isEqualTo(t("08:00"));
            assertThat(g.end()).isEqualTo(t("13:00"));
        });
        assertThat(result.diagnostics()).anyMatch(d -> d.message().contains("08:00–13:00: nobody who can do"));
    }

    @Test
    void shiftsAreUsuallyFiveToSevenHours() throws Exception {
        SchedulingInput input = new WeekFiles().load(Path.of("sample-data/week-51.json"));
        ScheduleResult result = solveValid(input.withSettings(input.settings().withTimeLimitSeconds(8)));

        long usual = result.shifts().stream().filter(s -> s.minutes() >= 300 && s.minutes() <= 420).count();
        assertThat(usual * 100 / result.shifts().size()).as("percent of shifts between 5 and 7 hours").isGreaterThanOrEqualTo(70);
    }

    @Test
    void aShortShiftIsStillUsedWhenNothingElseCoversTheGap() {
        SchedulingInput input = input(List.of(dayWithoutSkills(0, "09:00", "18:00", 1)), List.of(
                person("main", Set.of(), List.of(slot(0, "09:00", "15:00"))),
                person("evening", Set.of(), List.of(slot(0, "15:00", "18:00")))));

        ScheduleResult result = solveValid(input);

        assertThat(result.gaps()).isEmpty();
        assertThat(result.shifts()).contains(shift("evening", 0, "15:00", "18:00"));
    }

    @Test
    void shiftsAreCutToAvailabilityAndCoverTheDayWithoutGaps() {
        SchedulingInput input = input(List.of(day(0, "05:30", "21:00", 1)), List.of(
                person("early", Set.of("OPEN"), List.of(slot(0, "05:30", "14:00"))),
                person("late", Set.of("CLOSE"), List.of(slot(0, "15:00", "21:00"))),
                person("middle", Set.of(), List.of(slot(0, "10:00", "18:00")))));

        ScheduleResult result = solveValid(input);

        assertThat(result.gaps()).isEmpty();
        assertThat(result.shifts()).anySatisfy(s -> {
            assertThat(s.employeeId()).isEqualTo("early");
            assertThat(s.start()).isEqualTo(t("05:30"));
        });
        assertThat(result.shifts()).anySatisfy(s -> {
            assertThat(s.employeeId()).isEqualTo("late");
            assertThat(s.end()).isEqualTo(t("21:00"));
        });
    }

    @Test
    void whoOpensAndWhoClosesHasTheSkill() {
        SchedulingInput input = input(List.of(day(0, "06:00", "18:00", 1)), List.of(
                person("canOpen", Set.of("OPEN"), List.of(slot(0, "06:00", "12:00"))),
                person("student", Set.of(), List.of(slot(0, "06:00", "18:00"))),
                person("canClose", Set.of("CLOSE"), List.of(slot(0, "12:00", "18:00")))));

        ScheduleResult result = solveValid(input);

        assertThat(result.gaps()).isEmpty();
        assertThat(result.shifts()).filteredOn(s -> s.start().equals(t("06:00"))).extracting(Shift::employeeId).contains("canOpen");
        assertThat(result.shifts()).filteredOn(s -> s.end().equals(t("18:00"))).extracting(Shift::employeeId).contains("canClose");
    }

    @Test
    void missingOpenerIsReportedAsAGapButTheRestIsStillPlanned() throws Exception {
        SchedulingInput input = new WeekFiles().load(Path.of("sample-data/week-51-no-opener-thursday.json"));
        ScheduleResult result = solveValid(input.withSettings(input.settings().withTimeLimitSeconds(5)));

        assertThat(result.hasSchedule()).isTrue();
        assertThat(result.gaps()).filteredOn(g -> g.kind() == Gap.Kind.NO_OPENER)
                .singleElement().satisfies(g -> assertThat(g.date()).isEqualTo(MONDAY.plusDays(3)));
        assertThat(result.diagnostics()).extracting(Diagnostic::message)
                .contains("Thursday 17: nobody who can open (Open the store) is available at 05:30.");
        assertThat(result.shifts()).anyMatch(s -> s.date().equals(MONDAY.plusDays(4)));
    }

    @Test
    void uncoveredTimeIsNamedInPlainWords() {
        SchedulingInput input = input(List.of(dayWithoutSkills(0, "05:30", "17:00", 1)), List.of(
                person("a", Set.of(), List.of(slot(0, "09:00", "17:00")))));

        ScheduleResult result = solveValid(input);

        assertThat(result.gaps()).singleElement().satisfies(g -> {
            assertThat(g.start()).isEqualTo(t("05:30"));
            assertThat(g.end()).isEqualTo(t("09:00"));
        });
        assertThat(result.diagnostics()).extracting(Diagnostic::message)
                .contains("Monday 14 05:30–09:00: needs 1 person, nobody is available.");
    }

    @Test
    void availabilityShorterThanTheMinimumShiftIsNotUsed() {
        SchedulingInput input = input(List.of(dayWithoutSkills(0, "09:00", "17:00", 1)), List.of(
                person("short", Set.of(), List.of(slot(0, "09:00", "11:00"))),
                person("long", Set.of(), List.of(slot(0, "09:00", "17:00")))));

        ScheduleResult result = solveValid(input);

        assertThat(result.shifts()).extracting(Shift::employeeId).containsOnly("long");
    }

    @Test
    void weeklyCapIncludingApprovedOvertimeIsNeverExceeded() {
        EmployeeData eager = withOvertime(person("eager", Set.of("OPEN", "CLOSE"), allWeek("07:00", "15:00")), 60);
        EmployeeData capped = withMaxHours(person("capped", Set.of("OPEN", "CLOSE"), allWeek("07:00", "15:00")), 12);
        List<be.store.scheduler.scheduling.model.DayPlan> days = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            days.add(day(i, "07:00", "15:00", 1));
        }
        ScheduleResult result = solveValid(input(days, List.of(eager, capped)));

        assertThat(minutes(result).getOrDefault("eager", 0)).isLessThanOrEqualTo(20 * 60 - 60);
        assertThat(minutes(result).getOrDefault("capped", 0)).isLessThanOrEqualTo(12 * 60);
        assertThat(result.gaps()).isNotEmpty();
    }

    @Test
    void closingThenOpeningTheNextMorningIsNotAllowed() {
        SchedulingInput input = input(List.of(day(0, "05:30", "21:00", 1), day(1, "05:30", "21:00", 1)), List.of(
                person("both", Set.of("OPEN", "CLOSE"), List.of(slot(0, "18:00", "21:00"), slot(1, "05:30", "08:30")))));

        ScheduleResult result = solveValid(input);

        assertThat(result.shifts()).hasSize(1);
    }

    @Test
    void lockedShiftsAreKeptEvenOutsideAvailability() {
        Shift manual = shift("helper", 0, "05:30", "09:00");
        SchedulingInput input = input(List.of(dayWithoutSkills(0, "05:30", "21:00", 1)), List.of(
                person("helper", Set.of(), List.of(slot(0, "12:00", "21:00"))),
                person("other", Set.of(), List.of(slot(0, "09:00", "21:00")))))
                .withLocked(List.of(manual));

        ScheduleResult result = generator.generate(input);

        assertThat(result.shifts()).contains(manual);
        assertThat(result.shifts()).filteredOn(s -> s.employeeId().equals("helper")).hasSize(1);
        assertThat(validator.validate(input, result.shifts())).isEmpty();
    }

    @Test
    void someoneRemovedFromADayIsNotPlannedThatDayAgain() {
        SchedulingInput input = input(List.of(dayWithoutSkills(0, "09:00", "13:00", 1), dayWithoutSkills(1, "09:00", "13:00", 1)),
                List.of(person("removed", Set.of(), allWeek("09:00", "13:00"))))
                .withDaysOff(List.of(new DayOff("removed", MONDAY)));

        ScheduleResult result = solveValid(input);

        assertThat(result.shifts()).extracting(Shift::date).containsExactly(MONDAY.plusDays(1));
        assertThat(result.diagnostics()).extracting(Diagnostic::message)
                .contains("Monday 14 09:00–13:00: needs 1 person, nobody is available.");
    }

    @Test
    void shiftsFixedAgainstARuleNeverBlockTheRestOfTheWeek() {
        List<Shift> fixed = new ArrayList<>(List.of(shift("boss", 0, "15:00", "21:00"), shift("boss", 1, "05:30", "14:30")));
        for (int d = 2; d < 6; d++) {
            fixed.add(shift("boss", d, "10:00", "14:00"));
        }
        SchedulingInput input = input(List.of(day(0, "05:30", "21:00", 1), day(1, "05:30", "21:00", 1),
                day(2, "05:30", "21:00", 1), day(3, "05:30", "21:00", 1), day(4, "05:30", "21:00", 1),
                day(5, "05:30", "21:00", 1)), List.of(
                withMaxHours(person("boss", Set.of("OPEN", "CLOSE"), allWeek("05:30", "21:00")), 10),
                person("helper", Set.of("OPEN", "CLOSE"), allWeek("05:30", "21:00"))))
                .withLocked(fixed);

        ScheduleResult result = generator.generate(input);

        assertThat(result.hasSchedule()).as(result.diagnostics().toString()).isTrue();
        assertThat(result.shifts()).containsAll(fixed);
        assertThat(result.shifts()).anyMatch(s -> s.employeeId().equals("helper"));
    }

    @Test
    void restIsMeasuredFromTheExactEndOfAFixedShift() {
        SchedulingInput input = input(List.of(dayWithoutSkills(0, "05:30", "21:00", 1), dayWithoutSkills(1, "05:30", "12:00", 1)),
                List.of(person("a", Set.of(), allWeek("05:30", "21:00"))))
                .withLocked(List.of(shift("a", 0, "14:00", "20:10")));

        ScheduleResult result = generator.generate(input);

        assertThat(validator.validate(input, result.shifts())).isEmpty();
        assertThat(result.shifts()).anySatisfy(s -> {
            assertThat(s.date()).isEqualTo(MONDAY.plusDays(1));
            assertThat(s.start()).isEqualTo(t("07:30"));
        });
    }

    @Test
    void nonRespondersAndDeactivatedPeopleAreNeverPlanned() {
        SchedulingInput input = input(List.of(dayWithoutSkills(0, "09:00", "17:00", 1)), List.of(
                notSubmitted(person("silent", Set.of(), List.of(slot(0, "09:00", "17:00")))),
                be.store.scheduler.scheduling.TestData.inactive(person("gone", Set.of(), List.of(slot(0, "09:00", "17:00")))),
                person("worker", Set.of(), List.of(slot(0, "09:00", "17:00")))));

        ScheduleResult result = solveValid(input);

        assertThat(result.shifts()).extracting(Shift::employeeId).containsOnly("worker");
        assertThat(result.diagnostics()).extracting(Diagnostic::code).contains("NO_AVAILABILITY");
    }

    @Test
    void hoursAreSpreadFairlyBetweenIdenticalStudents() {
        List<be.store.scheduler.scheduling.model.DayPlan> days = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            days.add(dayWithoutSkills(i, "08:00", "18:00", 1));
        }
        List<EmployeeData> people = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            people.add(person("s" + i, Set.of(), allWeek("08:00", "18:00")));
        }
        ScheduleResult result = solveValid(input(days, people));

        IntSummaryStatistics stats = people.stream().mapToInt(p -> minutes(result).getOrDefault(p.id(), 0)).summaryStatistics();
        assertThat(result.gaps()).isEmpty();
        assertThat(stats.getMax() - stats.getMin()).as("spread in minutes, at most one usual shift").isLessThanOrEqualTo(5 * 60);
    }

    @Test
    void preferredTimesAreUsedWhenThereIsAChoice() {
        SchedulingInput input = input(List.of(dayWithoutSkills(0, "09:00", "13:00", 1)), List.of(
                person("neutral", Set.of(), List.of(slot(0, "09:00", "13:00"))),
                person("keen", Set.of(), List.of(be.store.scheduler.scheduling.TestData.preferred(0, "09:00", "13:00")))));

        ScheduleResult result = solveValid(input);

        assertThat(result.shifts()).extracting(Shift::employeeId).containsExactly("keen");
        assertThat(result.shifts().getFirst().start()).isEqualTo(LocalTime.of(9, 0));
    }
}
