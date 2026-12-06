package be.store.scheduler.scheduling.validation;

import be.store.scheduler.scheduling.model.DayPlan;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.Settings;
import be.store.scheduler.scheduling.model.Shift;
import be.store.scheduler.scheduling.time.Labels;
import be.store.scheduler.scheduling.time.Ranges;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

public final class HardConstraintValidator {

    public List<Violation> validate(SchedulingInput input, List<Shift> shifts) {
        List<Violation> out = new ArrayList<>();
        Map<String, EmployeeData> employees = input.employeesById();
        Settings settings = input.settings();
        Map<String, List<Shift>> byEmployee = new LinkedHashMap<>();

        for (Shift shift : shifts) {
            EmployeeData e = employees.get(shift.employeeId());
            if (e == null) {
                out.add(new Violation(Violation.Rule.UNKNOWN_EMPLOYEE, shift.employeeId(), shift.date(),
                        "Shift for an unknown person: " + shift));
                continue;
            }
            byEmployee.computeIfAbsent(e.id(), k -> new ArrayList<>()).add(shift);
            boolean locked = input.lockedFor(e.id(), shift.date()).filter(l -> l.equals(shift)).isPresent();
            String where = e.name() + " on " + Labels.day(shift.date()) + " " + Labels.range(shift.start(), shift.end());

            if (!e.active()) {
                out.add(new Violation(Violation.Rule.INACTIVE_EMPLOYEE, e.id(), shift.date(), where + ": person is deactivated."));
            }
            Optional<DayPlan> day = input.day(shift.date());
            if (day.isEmpty() || shift.start().isBefore(day.get().opensAt()) || shift.end().isAfter(day.get().closesAt())) {
                out.add(new Violation(Violation.Rule.OUTSIDE_STORE_HOURS, e.id(), shift.date(), where + ": outside store hours."));
            }
            if (!locked) {
                if (!e.submitted() || !Ranges.availableFor(e, shift.date(), shift.start(), shift.end())) {
                    out.add(new Violation(Violation.Rule.OUTSIDE_AVAILABILITY, e.id(), shift.date(),
                            where + ": not available for the whole shift."));
                }
                if (shift.minutes() < settings.minShiftMinutes()) {
                    out.add(new Violation(Violation.Rule.TOO_SHORT, e.id(), shift.date(),
                            where + ": shorter than " + Labels.hours(settings.minShiftMinutes()) + "."));
                }
                if (shift.minutes() > settings.maxShiftMinutes()) {
                    out.add(new Violation(Violation.Rule.TOO_LONG, e.id(), shift.date(),
                            where + ": longer than " + Labels.hours(settings.maxShiftMinutes()) + "."));
                }
            }
        }

        for (Map.Entry<String, List<Shift>> entry : byEmployee.entrySet()) {
            checkWeek(employees.get(entry.getKey()), entry.getValue(), settings, out);
        }

        for (Shift lock : input.locked()) {
            if (!shifts.contains(lock)) {
                out.add(new Violation(Violation.Rule.LOCK_NOT_KEPT, lock.employeeId(), lock.date(),
                        "A shift fixed by the manager is missing: " + lock));
            }
        }
        return out;
    }

    private static void checkWeek(EmployeeData e, List<Shift> worked, Settings settings, List<Violation> out) {
        List<Shift> sorted = new ArrayList<>(worked);
        sorted.sort(Comparator.comparing(Shift::date).thenComparing(Shift::start));

        Map<LocalDate, List<Shift>> byDay = new LinkedHashMap<>();
        sorted.forEach(s -> byDay.computeIfAbsent(s.date(), d -> new ArrayList<>()).add(s));
        byDay.forEach((date, list) -> {
            if (list.size() > 1) {
                out.add(new Violation(Violation.Rule.TWO_SHIFTS_SAME_DAY, e.id(), date,
                        e.name() + " has " + list.size() + " shifts on " + Labels.day(date) + "."));
            }
            int minutes = list.stream().mapToInt(Shift::minutes).sum();
            if (minutes > settings.maxMinutesPerDay()) {
                out.add(new Violation(Violation.Rule.DAILY_HOURS, e.id(), date,
                        e.name() + " works " + Labels.hours(minutes) + " on " + Labels.day(date)
                                + "; the limit is " + Labels.hours(settings.maxMinutesPerDay()) + "."));
            }
        });

        int week = sorted.stream().mapToInt(Shift::minutes).sum();
        if (week > e.weeklyCapMinutes(settings)) {
            out.add(new Violation(Violation.Rule.WEEKLY_HOURS, e.id(), null,
                    e.name() + " works " + Labels.hours(week + e.approvedOvertimeMinutes())
                            + " this week (with approved overtime); the limit is "
                            + Labels.hours(e.weeklyCapMinutes(settings) + e.approvedOvertimeMinutes()) + "."));
        }

        for (int i = 0; i + 1 < sorted.size(); i++) {
            Shift a = sorted.get(i);
            Shift b = sorted.get(i + 1);
            if (a.date().equals(b.date())) {
                continue;
            }
            long rest = Duration.between(a.date().atTime(a.end()), b.date().atTime(b.start())).toMinutes();
            if (rest < settings.minRestMinutes()) {
                out.add(new Violation(Violation.Rule.MIN_REST, e.id(), b.date(),
                        e.name() + " has only " + Labels.hours((int) rest) + " rest before " + Labels.day(b.date())
                                + "; the minimum is " + Labels.hours(settings.minRestMinutes()) + "."));
            }
        }

        int best = 0;
        int run = 0;
        LocalDate previous = null;
        for (LocalDate d : new TreeSet<>(byDay.keySet())) {
            run = previous != null && previous.plusDays(1).equals(d) ? run + 1 : 1;
            best = Math.max(best, run);
            previous = d;
        }
        if (settings.maxConsecutiveDays() > 0 && best > settings.maxConsecutiveDays()) {
            out.add(new Violation(Violation.Rule.CONSECUTIVE_DAYS, e.id(), null,
                    e.name() + " works " + best + " days in a row; the limit is " + settings.maxConsecutiveDays() + "."));
        }
    }
}
