package be.store.scheduler.schedule;

import be.store.scheduler.audit.AuditAction;
import be.store.scheduler.audit.AuditService;
import be.store.scheduler.audit.AuditService.Target;
import be.store.scheduler.common.BusinessRuleException;
import be.store.scheduler.common.NotFoundException;
import be.store.scheduler.employee.Employee;
import be.store.scheduler.employee.EmployeeRepository;
import be.store.scheduler.employee.Role;
import be.store.scheduler.scheduling.SchedulingInputFactory;
import be.store.scheduler.scheduling.SolverRun;
import be.store.scheduler.scheduling.SolverRunRepository;
import be.store.scheduler.scheduling.model.DayPlan;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.Shift;
import be.store.scheduler.scheduling.time.DayGrid;
import be.store.scheduler.scheduling.validation.CoverageCheck;
import be.store.scheduler.scheduling.validation.HardConstraintValidator;
import be.store.scheduler.scheduling.validation.Violation;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ScheduleEditService {

    private final ScheduleWeekRepository weeks;
    private final ShiftAssignmentRepository assignments;
    private final ShiftRemovalRepository removals;
    private final SolverRunRepository runs;
    private final EmployeeRepository employees;
    private final SchedulingInputFactory inputFactory;
    private final ScheduleMails mails;
    private final AuditService audit;
    private final Clock clock;
    private final HardConstraintValidator validator = new HardConstraintValidator();

    public ScheduleEditService(ScheduleWeekRepository weeks, ShiftAssignmentRepository assignments,
                               ShiftRemovalRepository removals, SolverRunRepository runs, EmployeeRepository employees,
                               SchedulingInputFactory inputFactory, ScheduleMails mails, AuditService audit, Clock clock) {
        this.weeks = weeks;
        this.assignments = assignments;
        this.removals = removals;
        this.runs = runs;
        this.employees = employees;
        this.inputFactory = inputFactory;
        this.mails = mails;
        this.audit = audit;
        this.clock = clock;
    }

    public record EditResult(boolean saved, List<String> warnings) {
    }

    @Transactional
    public EditResult add(Long weekId, Long employeeId, LocalDate date, LocalTime start, LocalTime end, boolean anyway) {
        ScheduleWeek week = lockForEdit(weekId);
        SchedulingInput input = inputFactory.build(week).withLocked(List.of());
        List<Shift> before = shifts(weekId);
        Shift shift = new Shift(String.valueOf(employeeId), date, start, end);
        requireFreeDay(before, shift);
        requireOnGrid(input, date, start, end);
        List<Shift> after = new ArrayList<>(before);
        after.add(shift);
        List<String> warnings = check(input, before, after, shift);
        if (!warnings.isEmpty() && !anyway) {
            return new EditResult(false, warnings);
        }

        ShiftAssignment saved = new ShiftAssignment(weekId, employeeId, date, start, end,
                ShiftAssignment.Source.MANUAL, true, null, Instant.now(clock));
        Employee employee = employee(employeeId);
        if (week.isPublished()) {
            saved.markChangedAfterPublish();
            mails.changed(employee, week, "mail.changed.added", ScheduleMails.shift(date, start, end));
        }
        assignments.save(saved);
        removals.undo(weekId, employeeId, date);
        audit.record(AuditAction.SHIFT_ADDED, target(week), null, state(week, employee, date, start, end, warnings));
        return new EditResult(true, warnings);
    }

    @Transactional
    public EditResult change(Long weekId, Long shiftId, LocalTime start, LocalTime end, boolean anyway) {
        ScheduleWeek week = lockForEdit(weekId);
        ShiftAssignment assignment = find(weekId, shiftId);
        return move(week, assignment, assignment.getDate(), start, end, anyway);
    }

    @Transactional
    public EditResult move(Long weekId, Long shiftId, LocalDate date, LocalTime start, LocalTime end, boolean anyway) {
        ScheduleWeek week = lockForEdit(weekId);
        return move(week, find(weekId, shiftId), date, start, end, anyway);
    }

    private EditResult move(ScheduleWeek week, ShiftAssignment assignment, LocalDate date, LocalTime start, LocalTime end,
                            boolean anyway) {
        Shift old = shift(assignment);
        Shift moved = new Shift(old.employeeId(), date, start, end);
        if (old.equals(moved)) {
            return new EditResult(true, List.of());
        }
        SchedulingInput input = inputFactory.build(week).withLocked(List.of());
        requireOnGrid(input, date, start, end);
        List<Shift> before = shifts(week.getId());
        List<Shift> after = new ArrayList<>(before);
        after.remove(old);
        requireFreeDay(after, moved);
        after.add(moved);
        List<String> warnings = check(input, before, after, moved);
        if (!warnings.isEmpty() && !anyway) {
            return new EditResult(false, warnings);
        }

        boolean otherDay = !old.date().equals(date);
        assignment.moveTo(date, start, end);
        Employee employee = employee(assignment.getEmployeeId());
        if (otherDay) {
            rememberRemoval(week, employee, old.date());
            removals.undo(week.getId(), employee.getId(), date);
        }
        if (week.isPublished()) {
            assignment.markChangedAfterPublish();
            mails.changed(employee, week, "mail.changed.moved", ScheduleMails.shift(old.date(), old.start(), old.end()),
                    ScheduleMails.shift(date, start, end));
        }
        audit.record(otherDay ? AuditAction.SHIFT_MOVED : AuditAction.SHIFT_CHANGED, target(week),
                state(week, employee, old.date(), old.start(), old.end(), List.of()),
                state(week, employee, date, start, end, warnings));
        return new EditResult(true, warnings);
    }

    @Transactional
    public EditResult replace(Long weekId, Long shiftId, Long employeeId, LocalTime start, LocalTime end, boolean anyway) {
        ScheduleWeek week = lockForEdit(weekId);
        ShiftAssignment assignment = find(weekId, shiftId);
        Shift old = shift(assignment);
        Shift taken = new Shift(String.valueOf(employeeId), old.date(), start, end);
        SchedulingInput input = inputFactory.build(week).withLocked(List.of());
        requireOnGrid(input, old.date(), start, end);
        List<Shift> before = shifts(weekId);
        List<Shift> after = new ArrayList<>(before);
        after.remove(old);
        requireFreeDay(after, taken);
        after.add(taken);
        List<String> warnings = check(input, before, after, taken);
        if (!warnings.isEmpty() && !anyway) {
            return new EditResult(false, warnings);
        }

        Employee leaves = employee(assignment.getEmployeeId());
        Employee takesOver = employee(employeeId);
        assignments.delete(assignment);
        rememberRemoval(week, leaves, old.date());
        ShiftAssignment saved = new ShiftAssignment(weekId, employeeId, old.date(), start, end,
                ShiftAssignment.Source.MANUAL, true, null, Instant.now(clock));
        if (week.isPublished()) {
            saved.markChangedAfterPublish();
            mails.changed(leaves, week, "mail.changed.removed", ScheduleMails.shift(old.date(), old.start(), old.end()));
            mails.changed(takesOver, week, "mail.changed.added", ScheduleMails.shift(old.date(), start, end));
        }
        assignments.save(saved);
        removals.undo(weekId, employeeId, old.date());
        audit.record(AuditAction.SHIFT_REPLACED, target(week),
                state(week, leaves, old.date(), old.start(), old.end(), List.of()),
                state(week, takesOver, old.date(), start, end, warnings));
        return new EditResult(true, warnings);
    }

    @Transactional
    public Employee remove(Long weekId, Long shiftId) {
        ScheduleWeek week = lockForEdit(weekId);
        ShiftAssignment assignment = find(weekId, shiftId);
        Employee employee = employee(assignment.getEmployeeId());
        LocalDate date = assignment.getDate();
        assignments.delete(assignment);
        rememberRemoval(week, employee, date);
        if (week.isPublished()) {
            mails.changed(employee, week, "mail.changed.removed",
                    ScheduleMails.shift(date, assignment.getStartTime(), assignment.getEndTime()));
        }
        audit.record(AuditAction.SHIFT_REMOVED, target(week),
                state(week, employee, date, assignment.getStartTime(), assignment.getEndTime(), List.of()), null);
        return employee;
    }

    @Transactional
    public void unlock(Long weekId, Long shiftId) {
        ScheduleWeek week = lockForEdit(weekId);
        ShiftAssignment assignment = find(weekId, shiftId);
        if (!assignment.isLocked()) {
            return;
        }
        assignment.setLocked(false);
        audit.record(AuditAction.SHIFT_UNLOCKED, target(week), null, state(week, employee(assignment.getEmployeeId()),
                assignment.getDate(), assignment.getStartTime(), assignment.getEndTime(), List.of()));
    }

    @Transactional
    public void undoRemoval(Long weekId, Long employeeId, LocalDate date) {
        ScheduleWeek week = lockForEdit(weekId);
        if (removals.undo(weekId, employeeId, date) > 0) {
            Map<String, Object> after = new LinkedHashMap<>();
            after.put("employee", employee(employeeId).shortName());
            after.put("date", date.toString());
            audit.record(AuditAction.SHIFT_REMOVAL_UNDONE, target(week), null, after);
        }
    }

    @Transactional
    public int publish(Long weekId) {
        ScheduleWeek week = lockForEdit(weekId);
        if (week.isPublished()) {
            throw new BusinessRuleException("publish.error.already");
        }
        List<ShiftAssignment> planned = assignments.findByWeekIdOrderByDateAscStartTimeAsc(weekId);
        if (planned.isEmpty()) {
            throw new BusinessRuleException("publish.error.empty");
        }
        SchedulingInput input = inputFactory.build(week);
        int gaps = CoverageCheck.gaps(input, planned.stream().map(ScheduleEditService::shift).toList()).size();
        week.publish(Instant.now(clock));

        int notified = 0;
        for (Employee e : employees.findAllForOverview()) {
            List<ShiftAssignment> own = planned.stream().filter(a -> a.getEmployeeId().equals(e.getId())).toList();
            if (e.isActive() && (e.getRole() != Role.ADMIN || !own.isEmpty())) {
                mails.published(e, week, own);
                notified++;
            }
        }
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("shifts", planned.size());
        after.put("gaps", gaps);
        after.put("notified", notified);
        audit.record(AuditAction.SCHEDULE_PUBLISHED, target(week), null, after);
        return notified;
    }

    @Transactional
    public int unpublish(Long weekId) {
        ScheduleWeek week = lockForEdit(weekId);
        if (!week.isPublished()) {
            throw new BusinessRuleException("unpublish.error.notPublished");
        }
        if (!LocalDate.now(clock).isBefore(week.getWeekStart())) {
            throw new BusinessRuleException("unpublish.error.started");
        }
        week.unpublish();
        List<ShiftAssignment> planned = assignments.findByWeekIdOrderByDateAscStartTimeAsc(weekId);
        planned.forEach(ShiftAssignment::clearChangedAfterPublish);
        List<Employee> people = employees.findAllById(planned.stream().map(ShiftAssignment::getEmployeeId).distinct().toList())
                .stream().filter(Employee::isActive).toList();
        people.forEach(e -> mails.unpublished(e, week));
        audit.record(AuditAction.SCHEDULE_UNPUBLISHED, target(week), null, Map.of("notified", people.size()));
        return people.size();
    }

    private void rememberRemoval(ScheduleWeek week, Employee employee, LocalDate date) {
        if (!removals.existsByWeekIdAndEmployeeIdAndDate(week.getId(), employee.getId(), date)) {
            removals.save(new ShiftRemoval(week.getId(), employee.getId(), date, Instant.now(clock)));
        }
    }

    private static void requireFreeDay(List<Shift> others, Shift shift) {
        if (others.stream().anyMatch(s -> s.employeeId().equals(shift.employeeId()) && s.date().equals(shift.date()))) {
            throw new BusinessRuleException("edit.error.sameDay");
        }
    }

    private List<String> check(SchedulingInput input, List<Shift> before, List<Shift> after, Shift shift) {
        EmployeeData person = input.employeesById().get(shift.employeeId());
        if (person == null || !person.active()) {
            throw new BusinessRuleException("edit.error.inactive");
        }
        int minutesBefore = minutes(before, person.id());
        int minutesAfter = minutes(after, person.id());
        if (minutesAfter > person.weeklyCapMinutes(input.settings()) && minutesAfter > minutesBefore) {
            throw new BusinessRuleException("edit.error.cap");
        }
        return warnings(validator, input, before, after, shift);
    }

    public static List<String> warnings(HardConstraintValidator validator, SchedulingInput input, List<Shift> before,
                                        List<Shift> after, Shift shift) {
        List<Violation> existing = validator.validate(input, before);
        return validator.validate(input, after).stream()
                .filter(v -> shift.employeeId().equals(v.employeeId()) && v.rule() != Violation.Rule.WEEKLY_HOURS)
                .filter(v -> shift.date().equals(v.date()) || !existing.contains(v))
                .map(Violation::message)
                .toList();
    }

    private static void requireOnGrid(SchedulingInput input, LocalDate date, LocalTime start, LocalTime end) {
        DayPlan day = input.day(date).orElseThrow(() -> new NotFoundException("Date outside week"));
        DayGrid grid = new DayGrid(day, input.settings().slotMinutes());
        boolean valid = start != null && end != null && end.isAfter(start)
                && grid.slots().stream().anyMatch(s -> s.start().equals(start))
                && grid.slots().stream().anyMatch(s -> s.end().equals(end));
        if (!valid) {
            throw new BusinessRuleException("edit.error.times");
        }
    }

    private ScheduleWeek lockForEdit(Long weekId) {
        ScheduleWeek week = weeks.findForUpdate(weekId)
                .orElseThrow(() -> new NotFoundException("Week " + weekId + " not found"));
        if (runs.findFirstByWeekIdAndStatus(weekId, SolverRun.RUNNING).isPresent()) {
            throw new BusinessRuleException("edit.error.running");
        }
        return week;
    }

    private ShiftAssignment find(Long weekId, Long shiftId) {
        return assignments.findById(shiftId).filter(a -> a.getWeekId().equals(weekId))
                .orElseThrow(() -> new NotFoundException("Shift " + shiftId + " not found"));
    }

    private Employee employee(Long id) {
        return employees.findById(id).orElseThrow(() -> new NotFoundException("Employee " + id + " not found"));
    }

    private List<Shift> shifts(Long weekId) {
        return assignments.findByWeekIdOrderByDateAscStartTimeAsc(weekId).stream().map(ScheduleEditService::shift).toList();
    }

    public static Shift shift(ShiftAssignment a) {
        return new Shift(String.valueOf(a.getEmployeeId()), a.getDate(), a.getStartTime(), a.getEndTime());
    }

    private static int minutes(List<Shift> shifts, String employeeId) {
        return shifts.stream().filter(s -> s.employeeId().equals(employeeId)).mapToInt(Shift::minutes).sum();
    }

    private static Target target(ScheduleWeek week) {
        return new Target("WEEK", String.valueOf(week.getId()), "Week " + week.isoWeek(), week.getWeekStart());
    }

    private static Map<String, Object> state(ScheduleWeek week, Employee employee, LocalDate date, LocalTime start,
                                             LocalTime end, List<String> warnings) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("employee", employee.shortName());
        state.put("employeeId", employee.getId());
        state.put("date", date.toString());
        state.put("start", start.toString());
        state.put("end", end.toString());
        state.put("published", week.isPublished());
        if (!warnings.isEmpty()) {
            state.put("warnings", warnings);
        }
        return state;
    }
}
