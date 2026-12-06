package be.store.scheduler.scheduling.validation;

import be.store.scheduler.scheduling.model.Gap;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.Shift;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static be.store.scheduler.scheduling.TestData.allWeek;
import static be.store.scheduler.scheduling.TestData.day;
import static be.store.scheduler.scheduling.TestData.input;
import static be.store.scheduler.scheduling.TestData.person;
import static be.store.scheduler.scheduling.TestData.shift;
import static be.store.scheduler.scheduling.TestData.slot;
import static be.store.scheduler.scheduling.TestData.week;
import static org.assertj.core.api.Assertions.assertThat;

class HardConstraintValidatorTest {

    private final HardConstraintValidator validator = new HardConstraintValidator();

    private List<Violation.Rule> rules(SchedulingInput input, Shift... shifts) {
        return validator.validate(input, List.of(shifts)).stream().map(Violation::rule).toList();
    }

    @Test
    void validShiftHasNoViolations() {
        SchedulingInput input = input(week("05:30", "21:00"), List.of(person("a", Set.of(), allWeek("05:30", "21:00"))));
        assertThat(rules(input, shift("a", 0, "05:30", "14:00"))).isEmpty();
    }

    @Test
    void detectsAvailabilityStoreHoursAndLength() {
        SchedulingInput input = input(week("05:30", "21:00"), List.of(person("a", Set.of(), List.of(slot(0, "15:00", "21:00")))));

        assertThat(rules(input, shift("a", 0, "14:00", "21:00"))).containsExactly(Violation.Rule.OUTSIDE_AVAILABILITY);
        assertThat(rules(input, shift("a", 0, "15:00", "17:00"))).containsExactly(Violation.Rule.TOO_SHORT);
        assertThat(rules(input, shift("a", 0, "15:00", "22:00")))
                .contains(Violation.Rule.OUTSIDE_STORE_HOURS, Violation.Rule.OUTSIDE_AVAILABILITY);
    }

    @Test
    void detectsDayAndWeekLimits() {
        SchedulingInput input = input(week("05:30", "21:00"), List.of(person("a", Set.of(), allWeek("05:30", "21:00"))));

        assertThat(rules(input, shift("a", 0, "05:30", "15:00")))
                .contains(Violation.Rule.TOO_LONG, Violation.Rule.DAILY_HOURS);
        assertThat(rules(input, shift("a", 0, "05:30", "09:00"), shift("a", 0, "15:00", "21:00")))
                .contains(Violation.Rule.TWO_SHIFTS_SAME_DAY);
        assertThat(rules(input, shift("a", 0, "15:00", "21:00"), shift("a", 1, "05:30", "10:00")))
                .containsExactly(Violation.Rule.MIN_REST);

        List<Shift> sixDays = new ArrayList<>();
        for (int d = 0; d < 6; d++) {
            sixDays.add(shift("a", d, "10:00", "13:00"));
        }
        assertThat(validator.validate(input, sixDays)).extracting(Violation::rule)
                .containsExactly(Violation.Rule.CONSECUTIVE_DAYS);

        List<Shift> tooMuch = new ArrayList<>();
        for (int d = 0; d < 5; d += 1) {
            tooMuch.add(shift("a", d, "06:00", "11:00"));
        }
        assertThat(validator.validate(input, tooMuch)).extracting(Violation::rule).containsExactly(Violation.Rule.WEEKLY_HOURS);
    }

    @Test
    void coverageCheckNamesGapsAndMissingOpener() {
        SchedulingInput input = input(List.of(day(0, "05:30", "21:00", 1)),
                List.of(person("student", Set.of(), allWeek("05:30", "21:00")), person("closer", Set.of("CLOSE"), allWeek("05:30", "21:00"))));

        List<Gap> gaps = CoverageCheck.gaps(input, List.of(shift("student", 0, "05:30", "12:00"), shift("closer", 0, "13:00", "21:00")));

        assertThat(gaps).extracting(Gap::kind).containsExactly(Gap.Kind.NOT_ENOUGH_PEOPLE, Gap.Kind.NO_OPENER);
        assertThat(gaps.getFirst().start().toString()).isEqualTo("12:00");
        assertThat(gaps.getFirst().end().toString()).isEqualTo("13:00");
    }
}
