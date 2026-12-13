package be.store.scheduler.availability;

import be.store.scheduler.audit.AuditAction;
import be.store.scheduler.audit.AuditService;
import be.store.scheduler.audit.AuditService.Target;
import be.store.scheduler.availability.AvailabilityViews.DayView;
import be.store.scheduler.availability.AvailabilityViews.MatrixRow;
import be.store.scheduler.availability.AvailabilityViews.MonthView;
import be.store.scheduler.availability.AvailabilityViews.ShiftView;
import be.store.scheduler.availability.AvailabilityViews.SlotView;
import be.store.scheduler.availability.AvailabilityViews.WeekMatrix;
import be.store.scheduler.availability.AvailabilityViews.WeekView;
import be.store.scheduler.common.BusinessRuleException;
import be.store.scheduler.common.NotFoundException;
import be.store.scheduler.employee.Employee;
import be.store.scheduler.employee.EmployeeRepository;
import be.store.scheduler.employee.Role;
import be.store.scheduler.employee.Skill;
import be.store.scheduler.rules.StoreSettings;
import be.store.scheduler.rules.StoreSettingsRepository;
import be.store.scheduler.schedule.DayHours;
import be.store.scheduler.schedule.ScheduleWeek;
import be.store.scheduler.schedule.ScheduleWeekRepository;
import be.store.scheduler.schedule.ShiftAssignment;
import be.store.scheduler.schedule.ShiftAssignmentRepository;
import be.store.scheduler.schedule.StoreCalendar;
import be.store.scheduler.schedule.WeekStatus;
import be.store.scheduler.schedule.Weeks;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Service
public class AvailabilityService {

    private static final LocalTime MIDNIGHT_END = LocalTime.of(23, 59);

    private final AvailabilitySlotRepository slots;
    private final AvailabilityWeekRepository weekStates;
    private final ScheduleWeekRepository scheduleWeeks;
    private final ShiftAssignmentRepository assignments;
    private final EmployeeRepository employees;
    private final StoreSettingsRepository settings;
    private final StoreCalendar calendar;
    private final AuditService audit;
    private final Clock clock;

    public AvailabilityService(AvailabilitySlotRepository slots, AvailabilityWeekRepository weekStates,
                               ScheduleWeekRepository scheduleWeeks, ShiftAssignmentRepository assignments,
                               EmployeeRepository employees,
                               StoreSettingsRepository settings, StoreCalendar calendar, AuditService audit, Clock clock) {
        this.slots = slots;
        this.weekStates = weekStates;
        this.scheduleWeeks = scheduleWeeks;
        this.assignments = assignments;
        this.employees = employees;
        this.settings = settings;
        this.calendar = calendar;
        this.audit = audit;
        this.clock = clock;
    }

    public record Actor(Long employeeId, boolean manager) {

        public static Actor self(Long employeeId) {
            return new Actor(employeeId, false);
        }

        public static Actor manager(Long employeeId) {
            return new Actor(employeeId, true);
        }
    }

    public record AddResult(int repeatedDays, int skippedDays) {
    }

    @Transactional(readOnly = true)
    public YearMonth defaultMonth(Long employeeId) {
        LocalDate monday = Weeks.mondayOf(today());
        for (int i = 0; i <= settings.current().getAvailabilityWeeksAhead(); i++) {
            LocalDate candidate = monday.plusWeeks(i);
            if (Instant.now(clock).isBefore(calendar.deadlineFor(candidate))) {
                return YearMonth.from(candidate.isBefore(today()) ? today() : candidate);
            }
        }
        return YearMonth.from(today());
    }

    @Transactional(readOnly = true)
    public MonthView month(Long employeeId, YearMonth month, boolean asManager) {
        LocalDate first = month.atDay(1);
        LocalDate last = month.atEndOfMonth();
        LocalDate from = Weeks.mondayOf(first);
        LocalDate to = Weeks.mondayOf(last).plusDays(6);
        List<WeekView> weeks = weekViews(employeeId, from, to, asManager, month);
        YearMonth earliest = YearMonth.from(today());
        YearMonth latest = YearMonth.from(horizonEnd());
        return new MonthView(month, month.minusMonths(1), month.plusMonths(1),
                month.isAfter(earliest), month.isBefore(latest), weeks);
    }

    @Transactional(readOnly = true)
    public WeekView week(Long employeeId, LocalDate monday, boolean asManager) {
        return weekViews(employeeId, monday, monday.plusDays(6), asManager, null).getFirst();
    }

    @Transactional
    public AddResult addRange(Actor actor, Long employeeId, LocalDate date, LocalTime start, LocalTime end,
                              boolean preferred, boolean repeatWeekly) {
        Employee employee = employee(employeeId);
        requireEditable(date, actor);
        LocalTime normalizedEnd = end != null && end.equals(LocalTime.MIDNIGHT) ? MIDNIGHT_END : end;
        if (start != null && normalizedEnd != null && !normalizedEnd.isAfter(start)) {
            throw new BusinessRuleException("validation.time.endAfterStart");
        }
        LocalTime[] clipped = resolve(date, start, normalizedEnd)
                .orElseThrow(() -> new BusinessRuleException("availability.error.outsideHours"));
        if (overlapsExisting(employeeId, date, clipped[0], clipped[1])) {
            throw new BusinessRuleException("availability.error.overlap");
        }
        save(employeeId, date, clipped[0], clipped[1], preferred);

        int repeated = 0;
        int skipped = 0;
        if (repeatWeekly) {
            for (LocalDate next = date.plusWeeks(1); !next.isAfter(horizonEnd()); next = next.plusWeeks(1)) {
                Optional<LocalTime[]> nextClip = resolve(next, start, normalizedEnd);
                if (isEditable(next, actor) && nextClip.isPresent()
                        && !overlapsExisting(employeeId, next, nextClip.get()[0], nextClip.get()[1])) {
                    save(employeeId, next, nextClip.get()[0], nextClip.get()[1], preferred);
                    repeated++;
                } else {
                    skipped++;
                }
            }
        }
        recordManagerChange(actor, employee, date, "added " + clipped[0] + "-" + clipped[1]
                + (repeated > 0 ? " (repeated " + repeated + " weeks)" : ""));
        return new AddResult(repeated, skipped);
    }

    @Transactional
    public void addOnRequest(Long employeeId, LocalDate date, LocalTime start, LocalTime end) {
        LocalTime from = start;
        LocalTime to = end;
        boolean preferred = false;
        for (AvailabilitySlot slot : slots.findByEmployeeIdAndDateOrderByStartTimeAsc(employeeId, date)) {
            if (slot.getStartTime().isAfter(to) || slot.getEndTime().isBefore(from)) {
                continue;
            }
            from = slot.getStartTime().isBefore(from) ? slot.getStartTime() : from;
            to = slot.getEndTime().isAfter(to) ? slot.getEndTime() : to;
            preferred |= slot.isPreferred();
            slots.delete(slot);
        }
        save(employeeId, date, from, to, preferred);
    }

    @Transactional
    public void cannotWorkWeek(Actor actor, Long employeeId, LocalDate monday) {
        if (!actor.manager() && !weekOpenForStudents(monday)) {
            throw new BusinessRuleException("availability.error.locked");
        }
        clearWeek(actor, employeeId, monday);
    }

    @Transactional(readOnly = true)
    public Optional<WeekView> nextOpenWeek(Long employeeId) {
        LocalDate monday = Weeks.mondayOf(today());
        LocalDate last = Weeks.mondayOf(horizonEnd());
        for (LocalDate m = monday; !m.isAfter(last); m = m.plusWeeks(1)) {
            if (weekOpenForStudents(m)) {
                return Optional.of(week(employeeId, m, false));
            }
        }
        return Optional.empty();
    }

    @Transactional(readOnly = true)
    public Optional<ShiftView> nextShift(Long employeeId) {
        LocalDate today = today();
        LocalTime now = LocalTime.now(clock);
        return assignments.findPublished(employeeId, today, horizonEnd()).stream()
                .filter(a -> a.getDate().isAfter(today) || a.getEndTime().isAfter(now))
                .findFirst().map(AvailabilityService::shiftView);
    }

    @Transactional
    public void setAllDay(Actor actor, Long employeeId, LocalDate date, boolean preferred) {
        Employee employee = employee(employeeId);
        requireEditable(date, actor);
        DayHours hours = calendar.hoursOn(date);
        slots.deleteRange(employeeId, date, date);
        save(employeeId, date, hours.opensAt(), hours.closesAt(), preferred);
        recordManagerChange(actor, employee, date, "all day");
    }

    @Transactional
    public void markUnavailable(Actor actor, Long employeeId, LocalDate date) {
        Employee employee = employee(employeeId);
        requireEditable(date, actor);
        slots.deleteRange(employeeId, date, date);
        fillWeek(employeeId, Weeks.mondayOf(date));
        recordManagerChange(actor, employee, date, "not available");
    }

    @Transactional
    public LocalDate deleteSlot(Actor actor, Long employeeId, Long slotId) {
        AvailabilitySlot slot = slots.findById(slotId)
                .filter(s -> s.getEmployeeId().equals(employeeId))
                .orElseThrow(() -> new NotFoundException("Availability not found"));
        requireEditable(slot.getDate(), actor);
        slots.delete(slot);
        fillWeek(employeeId, Weeks.mondayOf(slot.getDate()));
        recordManagerChange(actor, employee(employeeId), slot.getDate(),
                "removed " + slot.getStartTime() + "-" + slot.getEndTime());
        return slot.getDate();
    }

    @Transactional
    public void clearWeek(Actor actor, Long employeeId, LocalDate monday) {
        Employee employee = employee(employeeId);
        for (LocalDate day = monday; day.isBefore(monday.plusWeeks(1)); day = day.plusDays(1)) {
            if (isEditable(day, actor)) {
                slots.deleteRange(employeeId, day, day);
            }
        }
        fillWeek(employeeId, monday);
        recordManagerChange(actor, employee, monday, "cleared week");
    }

    @Transactional
    public void submitWeek(Actor actor, Long employeeId, LocalDate monday, String note) {
        Employee employee = employee(employeeId);
        if (!actor.manager() && !weekOpenForStudents(monday)) {
            throw new BusinessRuleException("availability.error.locked");
        }
        AvailabilityWeek state = weekState(employeeId, monday);
        boolean first = !state.isSubmitted();
        state.submit(Instant.now(clock));
        if (note != null) {
            state.setNote(note.length() > 300 ? note.substring(0, 300) : note, Instant.now(clock));
        }
        weekStates.save(state);
        if (first) {
            Target target = Target.of(employee).inWeek(monday);
            Map<String, Object> after = Map.of("week", monday.toString(), "slots", countSlots(employeeId, monday));
            if (actor.manager() && !actor.employeeId().equals(employeeId)) {
                audit.record(AuditAction.AVAILABILITY_CHANGED_BY_MANAGER, target, null, after);
            } else {
                audit.recordAs(employee, AuditAction.AVAILABILITY_SUBMITTED, target, null, after);
            }
        }
    }

    @Transactional(readOnly = true)
    public WeekMatrix matrix(LocalDate monday) {
        LocalDate sunday = monday.plusDays(6);
        Map<LocalDate, DayHours> hours = calendar.hoursBetween(monday, sunday);
        Map<Long, List<AvailabilitySlot>> slotsByEmployee = slots.findByDateBetweenOrderByDateAscStartTimeAsc(monday, sunday)
                .stream().collect(Collectors.groupingBy(AvailabilitySlot::getEmployeeId));
        Map<Long, AvailabilityWeek> states = new HashMap<>();
        weekStates.findForWeek(monday).forEach(w -> states.put(w.getEmployeeId(), w));
        StoreSettings s = settings.current();

        List<MatrixRow> rows = new ArrayList<>();
        int canOpen = 0;
        int canClose = 0;
        for (Employee e : employees.findAllForOverview()) {
            List<AvailabilitySlot> own = slotsByEmployee.getOrDefault(e.getId(), List.of());
            if (!e.isActive() || (e.getRole() == Role.ADMIN && own.isEmpty())) {
                continue;
            }
            AvailabilityWeek state = states.get(e.getId());
            boolean submitted = state != null && state.isSubmitted();
            Map<LocalDate, List<SlotView>> byDay = new TreeMap<>();
            hours.keySet().forEach(d -> byDay.put(d, new ArrayList<>()));
            int minutes = 0;
            for (AvailabilitySlot slot : own) {
                byDay.get(slot.getDate()).add(toView(slot, hours.get(slot.getDate())));
                minutes += slot.minutes();
            }
            if (submitted && has(e, s.getOpeningSkill())
                    && own.stream().anyMatch(x -> !x.getStartTime().isAfter(hours.get(x.getDate()).opensAt()))) {
                canOpen++;
            }
            if (submitted && has(e, s.getClosingSkill())
                    && own.stream().anyMatch(x -> !x.getEndTime().isBefore(hours.get(x.getDate()).closesAt()))) {
                canClose++;
            }
            rows.add(new MatrixRow(e.getId(), e.fullName(), e.getRole(), e.sortedSkills(), submitted,
                    state == null ? null : state.getNote(), byDay, minutes));
        }
        List<MatrixRow> missing = rows.stream().filter(r -> !r.submitted() && r.role() != Role.ADMIN).toList();
        int expected = (int) rows.stream().filter(r -> r.role() != Role.ADMIN).count();
        int submittedCount = (int) rows.stream().filter(r -> r.submitted() && r.role() != Role.ADMIN).count();
        Instant deadline = calendar.deadlineFor(monday);
        return new WeekMatrix(monday, new ArrayList<>(hours.values()), rows, missing, submittedCount, expected,
                canOpen, canClose, deadline, !Instant.now(clock).isBefore(deadline));
    }

    @Transactional(readOnly = true)
    public boolean weekOpenForStudents(LocalDate monday) {
        Optional<ScheduleWeek> week = scheduleWeeks.findByWeekStart(monday);
        if (week.isPresent() && week.get().getStatus() == WeekStatus.PUBLISHED) {
            return false;
        }
        return Instant.now(clock).isBefore(calendar.deadlineFor(monday));
    }

    private List<WeekView> weekViews(Long employeeId, LocalDate from, LocalDate to, boolean asManager, YearMonth month) {
        Map<LocalDate, DayHours> hours = calendar.hoursBetween(from, to);
        Map<LocalDate, List<AvailabilitySlot>> byDay = slots
                .findByEmployeeIdAndDateBetweenOrderByDateAscStartTimeAsc(employeeId, from, to)
                .stream().collect(Collectors.groupingBy(AvailabilitySlot::getDate, LinkedHashMap::new, Collectors.toList()));
        Map<LocalDate, AvailabilityWeek> states = new HashMap<>();
        weekStates.findForEmployee(employeeId, from, to).forEach(w -> states.put(w.getWeekStart(), w));
        Map<LocalDate, ShiftView> shifts = new HashMap<>();
        assignments.findPublished(employeeId, from, to).forEach(a -> shifts.put(a.getDate(), shiftView(a)));
        Actor actor = new Actor(null, asManager);
        LocalDate today = today();

        List<WeekView> result = new ArrayList<>();
        for (LocalDate monday = from; !monday.isAfter(to); monday = monday.plusWeeks(1)) {
            Instant deadline = calendar.deadlineFor(monday);
            List<DayView> days = new ArrayList<>();
            boolean anyEditable = false;
            for (int i = 0; i < 7; i++) {
                LocalDate date = monday.plusDays(i);
                DayHours dayHours = hours.get(date);
                List<SlotView> views = byDay.getOrDefault(date, List.of()).stream()
                        .map(slot -> toView(slot, dayHours)).toList();
                boolean editable = isEditable(date, actor);
                anyEditable |= editable;
                days.add(new DayView(date, month == null || YearMonth.from(date).equals(month), dayHours, views,
                        shifts.get(date), editable, date.isBefore(today), date.equals(today)));
            }
            AvailabilityWeek state = states.get(monday);
            result.add(new WeekView(monday, Weeks.isoWeek(monday), deadline.atZone(Weeks.ZONE),
                    !Instant.now(clock).isBefore(deadline), anyEditable, state != null && state.isSubmitted(),
                    state == null ? null : state.getNote(), days));
        }
        return result;
    }

    private boolean isEditable(LocalDate date, Actor actor) {
        if (date.isBefore(today()) || date.isAfter(horizonEnd())) {
            return false;
        }
        return actor.manager() || weekOpenForStudents(Weeks.mondayOf(date));
    }

    private void requireEditable(LocalDate date, Actor actor) {
        if (!isEditable(date, actor)) {
            throw new BusinessRuleException("availability.error.locked");
        }
    }

    private Optional<LocalTime[]> resolve(LocalDate date, LocalTime start, LocalTime end) {
        DayHours hours = calendar.hoursOn(date);
        return clip(date, start == null ? hours.opensAt() : start, end == null ? hours.closesAt() : end);
    }

    private Optional<LocalTime[]> clip(LocalDate date, LocalTime start, LocalTime end) {
        DayHours hours = calendar.hoursOn(date);
        LocalTime clippedStart = start.isBefore(hours.opensAt()) ? hours.opensAt() : start;
        LocalTime clippedEnd = end.isAfter(hours.closesAt()) ? hours.closesAt() : end;
        if (!clippedEnd.isAfter(clippedStart)) {
            return Optional.empty();
        }
        return Optional.of(new LocalTime[]{clippedStart, clippedEnd});
    }

    private boolean overlapsExisting(Long employeeId, LocalDate date, LocalTime start, LocalTime end) {
        return slots.findByEmployeeIdAndDateOrderByStartTimeAsc(employeeId, date).stream()
                .anyMatch(s -> s.overlaps(start, end));
    }

    private void save(Long employeeId, LocalDate date, LocalTime start, LocalTime end, boolean preferred) {
        slots.save(new AvailabilitySlot(employeeId, date, start, end, preferred, Instant.now(clock)));
        fillWeek(employeeId, Weeks.mondayOf(date));
    }

    private void fillWeek(Long employeeId, LocalDate monday) {
        AvailabilityWeek state = weekState(employeeId, monday);
        state.submit(Instant.now(clock));
        weekStates.save(state);
    }

    private AvailabilityWeek weekState(Long employeeId, LocalDate monday) {
        return weekStates.findById(new AvailabilityWeek.Key(employeeId, monday))
                .orElseGet(() -> new AvailabilityWeek(employeeId, monday, Instant.now(clock)));
    }

    private int countSlots(Long employeeId, LocalDate monday) {
        return slots.findByEmployeeIdAndDateBetweenOrderByDateAscStartTimeAsc(employeeId, monday, monday.plusDays(6)).size();
    }

    private void recordManagerChange(Actor actor, Employee employee, LocalDate date, String what) {
        if (actor.manager() && !employee.getId().equals(actor.employeeId())) {
            audit.record(AuditAction.AVAILABILITY_CHANGED_BY_MANAGER, Target.of(employee).inWeek(Weeks.mondayOf(date)), null,
                    Map.of("date", date.toString(), "change", what));
        }
    }

    private static SlotView toView(AvailabilitySlot slot, DayHours hours) {
        boolean fromOpening = !slot.getStartTime().isAfter(hours.opensAt());
        boolean untilClosing = !slot.getEndTime().isBefore(hours.closesAt());
        SlotView.Kind kind = fromOpening && untilClosing ? SlotView.Kind.ALL_DAY
                : untilClosing ? SlotView.Kind.FROM
                : fromOpening ? SlotView.Kind.UNTIL
                : SlotView.Kind.RANGE;
        return new SlotView(slot.getId(), slot.getStartTime(), slot.getEndTime(), slot.isPreferred(), kind);
    }

    private static ShiftView shiftView(ShiftAssignment a) {
        return new ShiftView(a.getDate(), a.getStartTime(), a.getEndTime(), a.isChangedAfterPublish());
    }

    private static boolean has(Employee e, Skill skill) {
        return skill == null || e.getSkills().stream().anyMatch(s -> s.getId().equals(skill.getId()));
    }

    private Employee employee(Long id) {
        return employees.findById(id).orElseThrow(() -> new NotFoundException("Employee " + id + " not found"));
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    private LocalDate horizonEnd() {
        return Weeks.mondayOf(today()).plusWeeks(settings.current().getAvailabilityWeeksAhead()).plusDays(6);
    }
}
