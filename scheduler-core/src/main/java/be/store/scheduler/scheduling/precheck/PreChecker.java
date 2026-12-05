package be.store.scheduler.scheduling.precheck;

import be.store.scheduler.scheduling.model.Diagnostic;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.LockedAssignment;
import be.store.scheduler.scheduling.model.ScheduleResult.Assignment;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.ShiftData;
import be.store.scheduler.scheduling.model.SkillRequirement;
import be.store.scheduler.scheduling.solver.Eligibility;
import be.store.scheduler.scheduling.time.Labels;
import be.store.scheduler.scheduling.validation.HardConstraintValidator;
import be.store.scheduler.scheduling.validation.Violation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Fast counting checks that run before the solver and explain, in plain language, why a week cannot be
 * scheduled: e.g. "Thursday Closing (17:00–22:00): requires 1 × CLOSE, but nobody with CLOSE is available."
 *
 * <p>ERROR diagnostics mean the week is certainly infeasible; INFO/WARNING ones are context for the manager.
 */
public final class PreChecker {

    private final HardConstraintValidator validator = new HardConstraintValidator();

    public List<Diagnostic> check(SchedulingInput input) {
        List<Diagnostic> out = new ArrayList<>();
        reportExcludedEmployees(input, out);
        checkLocks(input, out);

        for (ShiftData shift : input.shifts()) {
            List<EmployeeData> candidates = input.employees().stream()
                    .filter(e -> Eligibility.needsVariable(input, e, shift))
                    .toList();

            if (candidates.size() < shift.minStaff()) {
                out.add(Diagnostic.error("NOT_ENOUGH_STAFF", shift.id(), null,
                        Labels.shift(shift) + ": needs " + shift.minStaff() + " " + people(shift.minStaff())
                                + ", only " + candidates.size() + " " + (candidates.size() == 1 ? "is" : "are") + " available."));
            }
            for (SkillRequirement req : shift.requirements()) {
                long skilled = candidates.stream().filter(e -> e.hasSkill(req.skill())).count();
                if (skilled < req.minCount()) {
                    String who = skilled == 0
                            ? "nobody with " + req.skill() + " is available"
                            : "only " + skilled + " with " + req.skill() + " " + (skilled == 1 ? "is" : "are") + " available";
                    out.add(Diagnostic.error("MISSING_SKILL", shift.id(), req.skill(),
                            Labels.shift(shift) + ": requires " + req.minCount() + " × " + req.skill() + ", but " + who + "."));
                }
            }
        }
        return out;
    }

    private static void reportExcludedEmployees(SchedulingInput input, List<Diagnostic> out) {
        List<String> missing = input.employees().stream()
                .filter(e -> e.active() && !e.submitted())
                .map(EmployeeData::name)
                .toList();
        if (!missing.isEmpty()) {
            out.add(Diagnostic.info("NO_AVAILABILITY_SUBMITTED",
                    missing.size() + " " + people(missing.size()) + " did not submit availability and count as not available: "
                            + String.join(", ", missing)));
        }
    }

    /** Locks that refer to deactivated people, or that already break a personal rule among themselves. */
    private void checkLocks(SchedulingInput input, List<Diagnostic> out) {
        Map<String, EmployeeData> employees = input.employeesById();
        List<Assignment> lockedIn = new ArrayList<>();
        for (LockedAssignment lock : input.locked()) {
            if (!lock.assigned()) {
                continue;
            }
            EmployeeData emp = employees.get(lock.employeeId());
            if (emp != null && !emp.active()) {
                out.add(Diagnostic.warning("LOCK_INACTIVE", lock.shiftId(), null,
                        emp.name() + " is deactivated, so their locked shift " + lock.shiftId() + " is ignored."));
                continue;
            }
            lockedIn.add(new Assignment(lock.employeeId(), lock.shiftId()));
        }
        for (Violation v : validator.validate(input.withLocked(List.of()), lockedIn)) {
            if (v.rule() == Violation.Rule.OUTSIDE_AVAILABILITY) {
                out.add(Diagnostic.warning("LOCK_OUTSIDE_AVAILABILITY", v.shiftId(), null,
                        "Kept by hand outside availability: " + v.message()));
            } else if (v.rule().employeeLevel()) {
                out.add(Diagnostic.error("LOCKS_CONFLICT", v.shiftId(), null, "Locked shifts break a rule: " + v.message()));
            }
        }
    }

    private static String people(long n) {
        return n == 1 ? "person" : "people";
    }
}
