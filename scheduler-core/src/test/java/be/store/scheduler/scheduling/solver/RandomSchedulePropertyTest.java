package be.store.scheduler.scheduling.solver;

import be.store.scheduler.scheduling.model.AvailabilitySlot;
import be.store.scheduler.scheduling.model.DayPlan;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.ScheduleResult;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.Shift;
import be.store.scheduler.scheduling.validation.CoverageCheck;
import be.store.scheduler.scheduling.validation.HardConstraintValidator;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static be.store.scheduler.scheduling.TestData.MONDAY;
import static be.store.scheduler.scheduling.TestData.SKILLS;
import static be.store.scheduler.scheduling.TestData.settings;
import static org.assertj.core.api.Assertions.assertThat;

class RandomSchedulePropertyTest {

    private final ScheduleGenerator generator = new CpSatScheduleGenerator();
    private final HardConstraintValidator validator = new HardConstraintValidator();

    @Test
    void everyGeneratedScheduleKeepsAllPersonalRulesAndReportsItsGapsHonestly() {
        int fullyCovered = 0;
        for (long seed = 1; seed <= 25; seed++) {
            Random rnd = new Random(seed);
            SchedulingInput input = randomWeek(rnd);
            ScheduleResult result = generator.generate(input);

            assertThat(result.hasSchedule()).as("seed %d: %s", seed, result.diagnostics()).isTrue();
            assertThat(validator.validate(input, result.shifts())).as("seed %d", seed).isEmpty();
            assertThat(result.gaps()).as("seed %d", seed).isEqualTo(CoverageCheck.gaps(input, result.shifts()));
            for (Shift s : result.shifts()) {
                assertThat(s.minutes()).isBetween(input.settings().minShiftMinutes(), input.settings().maxShiftMinutes());
            }
            if (result.gaps().isEmpty()) {
                fullyCovered++;
            }
        }
        System.out.println("Random weeks fully covered: " + fullyCovered + " / 25");
        assertThat(fullyCovered).isGreaterThanOrEqualTo(8);
    }

    private static SchedulingInput randomWeek(Random rnd) {
        int dayCount = 3 + rnd.nextInt(3);
        List<DayPlan> days = new ArrayList<>();
        for (int d = 0; d < dayCount; d++) {
            LocalTime opens = rnd.nextBoolean() ? LocalTime.of(5, 30) : LocalTime.of(6, 30);
            List<DayPlan.CoverageNeed> needs = new ArrayList<>();
            needs.add(new DayPlan.CoverageNeed(opens, LocalTime.of(21, 0), 1));
            if (rnd.nextInt(3) == 0) {
                needs.add(new DayPlan.CoverageNeed(LocalTime.of(11, 0), LocalTime.of(15, 0), 2));
            }
            days.add(new DayPlan(MONDAY.plusDays(d), opens, LocalTime.of(21, 0), needs, "OPEN", "CLOSE"));
        }
        List<EmployeeData> people = new ArrayList<>();
        int count = 8 + rnd.nextInt(6);
        for (int i = 0; i < count; i++) {
            int pattern = rnd.nextInt(4);
            Set<String> skills = new HashSet<>();
            if ((pattern == 0 || pattern == 3) && rnd.nextDouble() < 0.8) {
                skills.add("OPEN");
            }
            if ((pattern == 2 || pattern == 3) && rnd.nextDouble() < 0.8) {
                skills.add("CLOSE");
            }
            List<AvailabilitySlot> slots = new ArrayList<>();
            for (DayPlan day : days) {
                if (rnd.nextDouble() < 0.65) {
                    LocalTime from = switch (pattern) {
                        case 0, 3 -> day.opensAt();
                        case 1 -> LocalTime.of(9 + rnd.nextInt(3), 0);
                        default -> LocalTime.of(13 + rnd.nextInt(3), 0);
                    };
                    LocalTime to = switch (pattern) {
                        case 0 -> LocalTime.of(12 + rnd.nextInt(3), 0);
                        case 1 -> LocalTime.of(15 + rnd.nextInt(3), 0);
                        default -> day.closesAt();
                    };
                    slots.add(new AvailabilitySlot(day.date(), from, to, rnd.nextInt(4) == 0));
                }
            }
            Integer max = rnd.nextDouble() < 0.2 ? (8 + rnd.nextInt(12)) * 60 : null;
            people.add(new EmployeeData("e" + i, "Person " + i, skills, rnd.nextDouble() < 0.2 ? 6 * 60 : null, max,
                    rnd.nextDouble() < 0.2, rnd.nextDouble() > 0.05, rnd.nextDouble() > 0.1,
                    rnd.nextDouble() < 0.1 ? 30 : 0, slots));
        }
        return new SchedulingInput(days, people, List.of(), SKILLS, settings().withTimeLimitSeconds(2));
    }
}
