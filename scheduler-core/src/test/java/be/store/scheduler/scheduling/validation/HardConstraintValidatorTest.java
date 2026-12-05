package be.store.scheduler.scheduling.validation;

import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.LockedAssignment;
import be.store.scheduler.scheduling.model.ScheduleResult.Assignment;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.ShiftData;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static be.store.scheduler.scheduling.TestData.allWeek;
import static be.store.scheduler.scheduling.TestData.employee;
import static be.store.scheduler.scheduling.TestData.inactive;
import static be.store.scheduler.scheduling.TestData.settings;
import static be.store.scheduler.scheduling.TestData.shift;
import static be.store.scheduler.scheduling.TestData.slot;
import static be.store.scheduler.scheduling.TestData.withOvertime;
import static org.assertj.core.api.Assertions.assertThat;

/** The validator must catch every kind of broken rule, otherwise "the solver output passes it" proves nothing. */
class HardConstraintValidatorTest {

    private final HardConstraintValidator validator = new HardConstraintValidator();

    private List<Violation.Rule> rules(SchedulingInput input, Assignment... assignments) {
        return validator.validate(input, List.of(assignments)).stream().map(Violation::rule).toList();
    }

    private static Assignment a(String e, String s) {
        return new Assignment(e, s);
    }

    @Test
    void validScheduleHasNoViolations() {
        ShiftData closing = shift("MON-Closing", 0, "17:00", "22:00", 2, 3, "CLOSE:1");
        SchedulingInput input = new SchedulingInput(
                List.of(employee("closer", Set.of("CLOSE"), allWeek()), employee("student", allWeek())),
                List.of(closing), List.of(), settings());
        assertThat(rules(input, a("closer", "MON-Closing"), a("student", "MON-Closing"))).isEmpty();
    }

    @Test
    void detectsStaffingAndSkillProblems() {
        ShiftData closing = shift("MON-Closing", 0, "17:00", "22:00", 2, 2, "CLOSE:1");
        SchedulingInput input = new SchedulingInput(
                List.of(employee("s1", allWeek()), employee("s2", allWeek()), employee("s3", allWeek())),
                List.of(closing), List.of(), settings());

        assertThat(rules(input, a("s1", "MON-Closing"))).contains(Violation.Rule.UNDERSTAFFED, Violation.Rule.MISSING_SKILL);
        assertThat(rules(input, a("s1", "MON-Closing"), a("s2", "MON-Closing"), a("s3", "MON-Closing")))
                .contains(Violation.Rule.OVERSTAFFED);
    }

    @Test
    void detectsAvailabilityAndInactiveAndOverlap() {
        ShiftData morning = shift("MON-Morning", 0, "07:00", "13:00", 0, 3);
        ShiftData longShift = shift("MON-Long", 0, "10:00", "16:00", 0, 3);
        EmployeeData partTime = employee("part", List.of(slot(0, "08:00", "13:00")));
        SchedulingInput input = new SchedulingInput(
                List.of(partTime, inactive(employee("gone", allWeek())), employee("busy", allWeek())),
                List.of(morning, longShift), List.of(), settings());

        assertThat(rules(input, a("part", "MON-Morning"))).containsExactly(Violation.Rule.OUTSIDE_AVAILABILITY);
        assertThat(rules(input, a("gone", "MON-Morning"))).containsExactly(Violation.Rule.INACTIVE_EMPLOYEE);
        assertThat(rules(input, a("busy", "MON-Morning"), a("busy", "MON-Long"))).contains(Violation.Rule.OVERLAP);
    }

    @Test
    void detectsWeeklyCapIncludingApprovedOvertime() {
        List<ShiftData> shifts = new ArrayList<>();
        List<Assignment> assignments = new ArrayList<>();
        for (int d = 0; d < 4; d++) {
            shifts.add(shift(d + "-Day", d, "09:00", "14:00", 0, 1)); // 4 × 5 h = 20 h, exactly the cap
            assignments.add(a("e", d + "-Day"));
        }
        SchedulingInput atCap = new SchedulingInput(List.of(employee("e", allWeek())), shifts, List.of(), settings());
        assertThat(validator.validate(atCap, assignments)).isEmpty();

        SchedulingInput withOvertime = new SchedulingInput(List.of(withOvertime(employee("e", allWeek()), 30)),
                shifts, List.of(), settings());
        assertThat(validator.validate(withOvertime, assignments)).extracting(Violation::rule)
                .containsExactly(Violation.Rule.WEEKLY_HOURS);
    }

    @Test
    void detectsDailyLimitsRestAndConsecutiveDays() {
        ShiftData morning = shift("MON-Morning", 0, "07:00", "13:00", 0, 3);
        ShiftData afternoon = shift("MON-Afternoon", 0, "13:00", "17:00", 0, 3);
        ShiftData closing = shift("MON-Closing", 0, "17:00", "22:00", 0, 3);
        ShiftData tuesdayMorning = shift("TUE-Morning", 1, "07:00", "13:00", 0, 3);
        SchedulingInput input = new SchedulingInput(List.of(employee("e", allWeek())),
                List.of(morning, afternoon, closing, tuesdayMorning), List.of(), settings());

        assertThat(rules(input, a("e", "MON-Morning"), a("e", "MON-Afternoon"), a("e", "MON-Closing")))
                .contains(Violation.Rule.DAILY_HOURS, Violation.Rule.SHIFTS_PER_DAY);
        assertThat(rules(input, a("e", "MON-Closing"), a("e", "TUE-Morning"))).containsExactly(Violation.Rule.MIN_REST);

        List<ShiftData> sixDays = new ArrayList<>();
        List<Assignment> assignments = new ArrayList<>();
        for (int d = 0; d < 6; d++) {
            sixDays.add(shift(d + "-Short", d, "10:00", "13:00", 0, 1));
            assignments.add(a("e", d + "-Short"));
        }
        SchedulingInput week = new SchedulingInput(List.of(employee("e", allWeek())), sixDays, List.of(), settings());
        assertThat(validator.validate(week, assignments)).extracting(Violation::rule)
                .containsExactly(Violation.Rule.CONSECUTIVE_DAYS);
    }

    @Test
    void detectsLocksAndExclusionsThatWereNotKept() {
        ShiftData morning = shift("MON-Morning", 0, "07:00", "13:00", 0, 3);
        SchedulingInput input = new SchedulingInput(List.of(employee("a", allWeek()), employee("b", allWeek())),
                List.of(morning), List.of(LockedAssignment.assign("a", "MON-Morning"), LockedAssignment.exclude("b", "MON-Morning")),
                settings());
        assertThat(rules(input, a("b", "MON-Morning")))
                .containsExactlyInAnyOrder(Violation.Rule.LOCK_NOT_KEPT, Violation.Rule.EXCLUSION_NOT_KEPT);
    }
}
