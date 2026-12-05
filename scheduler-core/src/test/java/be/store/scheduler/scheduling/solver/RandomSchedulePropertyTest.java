package be.store.scheduler.scheduling.solver;

import be.store.scheduler.scheduling.model.AvailabilitySlot;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.LockedAssignment;
import be.store.scheduler.scheduling.model.ScheduleResult;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.ShiftData;
import be.store.scheduler.scheduling.model.SolverStatus;
import be.store.scheduler.scheduling.validation.HardConstraintValidator;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static be.store.scheduler.scheduling.TestData.settings;
import static be.store.scheduler.scheduling.TestData.shift;
import static be.store.scheduler.scheduling.TestData.slot;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Property-style test: for many random weeks, whenever the solver returns a schedule, that schedule must pass
 * every hard rule of the independent validator. Seeded, so failures are reproducible.
 */
class RandomSchedulePropertyTest {

    private static final String[] SKILLS = {"OPEN", "CLOSE", "CASH_COUNT", "BAKERY"};
    private static final String[][] RANGES = {
            {"07:00", "13:00"}, {"13:00", "17:00"}, {"17:00", "22:00"}, {"07:00", "17:00"}, {"13:00", "22:00"},
            {"07:00", "22:00"}, {"07:00", "22:00"}, {"07:00", "22:00"}, {"09:00", "15:00"}, {"18:00", "22:00"}};

    private final ScheduleGenerator generator = new CpSatScheduleGenerator();
    private final HardConstraintValidator validator = new HardConstraintValidator();

    @Test
    void everySolverScheduleSatisfiesAllHardRules() {
        int schedulesFound = 0;
        for (long seed = 1; seed <= 40; seed++) {
            Random rnd = new Random(seed);
            SchedulingInput input = randomWeek(rnd);
            ScheduleResult result = generator.generate(input);

            assertThat(result.status()).as("seed %d", seed).isNotIn(SolverStatus.ERROR);
            if (result.hasSchedule()) {
                schedulesFound++;
                assertThat(validator.validate(input, result.assignments())).as("seed %d", seed).isEmpty();
            } else {
                assertThat(result.assignments()).isEmpty();
                assertThat(result.diagnostics()).as("an infeasible week must explain itself (seed %d)", seed).isNotEmpty();
            }
        }
        System.out.println("Random weeks with a schedule: " + schedulesFound + " / 40");
        assertThat(schedulesFound).as("the generator should produce enough feasible weeks to be meaningful").isGreaterThanOrEqualTo(10);
    }

    private static SchedulingInput randomWeek(Random rnd) {
        List<ShiftData> shifts = new ArrayList<>();
        int days = 3 + rnd.nextInt(3);
        for (int d = 0; d < days; d++) {
            shifts.add(shift(d + "-Morning", d, "07:00", "13:00", 1 + rnd.nextInt(2), 3, "OPEN:1"));
            shifts.add(shift(d + "-Afternoon", d, "13:00", "17:00", rnd.nextInt(2), 2));
            shifts.add(rnd.nextBoolean()
                    ? shift(d + "-Closing", d, "17:00", "22:00", 2, 3, "CLOSE:1", "CASH_COUNT:1")
                    : shift(d + "-Closing", d, "17:00", "22:00", 1, 2, "CLOSE:1"));
        }

        List<EmployeeData> employees = new ArrayList<>();
        int count = 12 + rnd.nextInt(7);
        for (int i = 0; i < count; i++) {
            Set<String> skills = new HashSet<>();
            for (String skill : SKILLS) {
                if (rnd.nextDouble() < 0.4) {
                    skills.add(skill);
                }
            }
            List<AvailabilitySlot> slots = new ArrayList<>();
            for (int d = 0; d < days; d++) {
                if (rnd.nextDouble() < 0.8) {
                    String[] r = RANGES[rnd.nextInt(RANGES.length)];
                    slots.add(slot(d, r[0], r[1]));
                }
            }
            Integer max = rnd.nextDouble() < 0.2 ? (8 + rnd.nextInt(12)) * 60 : null;
            Integer min = rnd.nextDouble() < 0.3 ? 8 * 60 : null;
            boolean active = rnd.nextDouble() > 0.05;
            boolean submitted = rnd.nextDouble() > 0.1;
            int overtime = rnd.nextDouble() < 0.1 ? 30 : 0;
            employees.add(new EmployeeData("e" + i, "Employee " + i, skills, min, max, rnd.nextDouble() < 0.2,
                    active, submitted, overtime, slots));
        }

        // Occasionally exclude someone from a shift by hand.
        List<LockedAssignment> locked = new ArrayList<>();
        if (rnd.nextBoolean()) {
            locked.add(LockedAssignment.exclude("e" + rnd.nextInt(count), shifts.get(rnd.nextInt(shifts.size())).id()));
        }
        return new SchedulingInput(employees, shifts, locked, settings().withTimeLimitSeconds(3));
    }
}
