package be.store.scheduler.scheduling.validation;

import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.LockedAssignment;
import be.store.scheduler.scheduling.model.ScheduleResult.Assignment;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.Settings;
import be.store.scheduler.scheduling.model.ShiftData;
import be.store.scheduler.scheduling.model.SkillRequirement;
import be.store.scheduler.scheduling.time.Labels;
import be.store.scheduler.scheduling.time.TimeRanges;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Checks any schedule, made by the solver or by hand, against every hard rule.
 *
 * <p>Written independently from the CP-SAT model on purpose: it is a second implementation of the same rules,
 * so tests can assert that every solver output passes it, and the web app can use it on manual edits.
 */
public final class HardConstraintValidator {

    public List<Violation> validate(SchedulingInput input, List<Assignment> assignments) {
        List<Violation> violations = new ArrayList<>();
        Map<String, EmployeeData> employees = input.employeesById();
        Map<String, ShiftData> shifts = input.shiftsById();
        Settings settings = input.settings();

        Map<String, List<ShiftData>> byEmployee = new LinkedHashMap<>();
        Map<String, List<EmployeeData>> byShift = new LinkedHashMap<>();
        Set<Assignment> seen = new HashSet<>();

        for (Assignment a : assignments) {
            EmployeeData emp = employees.get(a.employeeId());
            ShiftData shift = shifts.get(a.shiftId());
            if (emp == null || shift == null) {
                violations.add(new Violation(Violation.Rule.UNKNOWN_REFERENCE, a.employeeId(), a.shiftId(),
                        "Assignment refers to an unknown employee or shift: " + a));
                continue;
            }
            if (!seen.add(a)) {
                violations.add(new Violation(Violation.Rule.DUPLICATE_ASSIGNMENT, emp.id(), shift.id(),
                        emp.name() + " is assigned twice to " + Labels.shift(shift) + "."));
                continue;
            }
            byEmployee.computeIfAbsent(emp.id(), k -> new ArrayList<>()).add(shift);
            byShift.computeIfAbsent(shift.id(), k -> new ArrayList<>()).add(emp);

            if (!emp.active()) {
                violations.add(new Violation(Violation.Rule.INACTIVE_EMPLOYEE, emp.id(), shift.id(),
                        emp.name() + " is deactivated but assigned to " + Labels.shift(shift) + "."));
            }
            if (!emp.submitted() || !TimeRanges.covers(emp.availability(), shift)) {
                violations.add(new Violation(Violation.Rule.OUTSIDE_AVAILABILITY, emp.id(), shift.id(),
                        emp.name() + " is not available for the whole of " + Labels.shift(shift) + "."));
            }
        }

        for (ShiftData shift : input.shifts()) {
            List<EmployeeData> staff = byShift.getOrDefault(shift.id(), List.of());
            if (staff.size() < shift.minStaff()) {
                violations.add(new Violation(Violation.Rule.UNDERSTAFFED, null, shift.id(),
                        Labels.shift(shift) + " needs " + shift.minStaff() + " people but has " + staff.size() + "."));
            }
            if (staff.size() > shift.maxStaff()) {
                violations.add(new Violation(Violation.Rule.OVERSTAFFED, null, shift.id(),
                        Labels.shift(shift) + " allows at most " + shift.maxStaff() + " people but has " + staff.size() + "."));
            }
            for (SkillRequirement req : shift.requirements()) {
                long count = staff.stream().filter(e -> e.hasSkill(req.skill())).count();
                if (count < req.minCount()) {
                    violations.add(new Violation(Violation.Rule.MISSING_SKILL, null, shift.id(),
                            Labels.shift(shift) + " needs " + req.minCount() + " × " + req.skill() + " but has " + count + "."));
                }
            }
        }

        for (Map.Entry<String, List<ShiftData>> entry : byEmployee.entrySet()) {
            checkEmployeeWeek(employees.get(entry.getKey()), entry.getValue(), settings, violations);
        }

        Set<String> assigned = new HashSet<>();
        assignments.forEach(a -> assigned.add(a.employeeId() + "|" + a.shiftId()));
        for (LockedAssignment lock : input.locked()) {
            boolean present = assigned.contains(lock.employeeId() + "|" + lock.shiftId());
            if (lock.assigned() && !present) {
                violations.add(new Violation(Violation.Rule.LOCK_NOT_KEPT, lock.employeeId(), lock.shiftId(),
                        "Locked assignment " + lock.employeeId() + " → " + lock.shiftId() + " is missing."));
            } else if (!lock.assigned() && present) {
                violations.add(new Violation(Violation.Rule.EXCLUSION_NOT_KEPT, lock.employeeId(), lock.shiftId(),
                        lock.employeeId() + " was removed from " + lock.shiftId() + " by hand but is assigned again."));
            }
        }
        return violations;
    }

    private static void checkEmployeeWeek(EmployeeData emp, List<ShiftData> worked, Settings settings, List<Violation> out) {
        List<ShiftData> sorted = new ArrayList<>(worked);
        sorted.sort(Comparator.comparing(ShiftData::start));

        for (int i = 0; i < sorted.size(); i++) {
            for (int j = i + 1; j < sorted.size(); j++) {
                ShiftData a = sorted.get(i);
                ShiftData b = sorted.get(j);
                if (TimeRanges.overlap(a, b)) {
                    out.add(new Violation(Violation.Rule.OVERLAP, emp.id(), b.id(),
                            emp.name() + " is on two overlapping shifts: " + Labels.shift(a) + " and " + Labels.shift(b) + "."));
                } else if (TimeRanges.violatesRest(a, b, settings.minRestMinutes())) {
                    out.add(new Violation(Violation.Rule.MIN_REST, emp.id(), b.id(),
                            emp.name() + " has less than " + Labels.hours(settings.minRestMinutes()) + " rest between "
                                    + Labels.shift(a) + " and " + Labels.shift(b) + "."));
                }
            }
        }

        int weekMinutes = sorted.stream().mapToInt(ShiftData::durationMinutes).sum();
        int cap = emp.weeklyCapMinutes(settings);
        if (weekMinutes > cap) {
            out.add(new Violation(Violation.Rule.WEEKLY_HOURS, emp.id(), null,
                    emp.name() + " would work " + Labels.hours(weekMinutes + emp.approvedOvertimeMinutes())
                            + " this week (including approved overtime); the limit is "
                            + Labels.hours(cap + emp.approvedOvertimeMinutes()) + "."));
        }

        Map<LocalDate, List<ShiftData>> byDay = new TreeMap<>();
        sorted.forEach(s -> byDay.computeIfAbsent(s.date(), d -> new ArrayList<>()).add(s));
        byDay.forEach((day, list) -> {
            int dayMinutes = list.stream().mapToInt(ShiftData::durationMinutes).sum();
            if (dayMinutes > settings.maxMinutesPerDay()) {
                out.add(new Violation(Violation.Rule.DAILY_HOURS, emp.id(), list.getFirst().id(),
                        emp.name() + " would work " + Labels.hours(dayMinutes) + " on " + Labels.dayName(list.getFirst())
                                + "; the limit is " + Labels.hours(settings.maxMinutesPerDay()) + "."));
            }
            if (list.size() > settings.maxShiftsPerDay()) {
                out.add(new Violation(Violation.Rule.SHIFTS_PER_DAY, emp.id(), list.getFirst().id(),
                        emp.name() + " has " + list.size() + " shifts on " + Labels.dayName(list.getFirst())
                                + "; the limit is " + settings.maxShiftsPerDay() + "."));
            }
        });

        int run = longestRun(new TreeSet<>(byDay.keySet()));
        if (settings.maxConsecutiveDays() > 0 && run > settings.maxConsecutiveDays()) {
            out.add(new Violation(Violation.Rule.CONSECUTIVE_DAYS, emp.id(), null,
                    emp.name() + " would work " + run + " days in a row; the limit is " + settings.maxConsecutiveDays() + "."));
        }
    }

    private static int longestRun(TreeSet<LocalDate> days) {
        int best = 0;
        int current = 0;
        LocalDate previous = null;
        for (LocalDate d : days) {
            current = previous != null && previous.plusDays(1).equals(d) ? current + 1 : 1;
            best = Math.max(best, current);
            previous = d;
        }
        return best;
    }
}
