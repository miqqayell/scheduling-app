package be.store.scheduler.schedule;

import be.store.scheduler.common.NotFoundException;
import be.store.scheduler.employee.Employee;
import be.store.scheduler.employee.EmployeeRepository;
import be.store.scheduler.employee.Skill;
import be.store.scheduler.scheduling.ScheduleViewService;
import be.store.scheduler.scheduling.ScheduleViewService.DayColumn;
import be.store.scheduler.scheduling.SchedulingInputFactory;
import be.store.scheduler.scheduling.model.DayPlan;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.Gap;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.Settings;
import be.store.scheduler.scheduling.model.Shift;
import be.store.scheduler.scheduling.time.DayGrid;
import be.store.scheduler.scheduling.time.Ranges;
import be.store.scheduler.scheduling.validation.CoverageCheck;
import be.store.scheduler.scheduling.validation.HardConstraintValidator;
import be.store.scheduler.scheduling.validation.Violation;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class DayEditViewService {

    private final ScheduleWeekRepository weeks;
    private final ShiftAssignmentRepository assignments;
    private final ShiftRemovalRepository removals;
    private final ShiftRequestRepository requests;
    private final EmployeeRepository employees;
    private final SchedulingInputFactory inputFactory;
    private final ScheduleViewService views;
    private final Clock clock;
    private final HardConstraintValidator validator = new HardConstraintValidator();

    public DayEditViewService(ScheduleWeekRepository weeks, ShiftAssignmentRepository assignments,
                              ShiftRemovalRepository removals, ShiftRequestRepository requests,
                              EmployeeRepository employees, SchedulingInputFactory inputFactory,
                              ScheduleViewService views, Clock clock) {
        this.weeks = weeks;
        this.assignments = assignments;
        this.removals = removals;
        this.requests = requests;
        this.employees = employees;
        this.inputFactory = inputFactory;
        this.views = views;
        this.clock = clock;
    }

    public enum State { AVAILABLE, PARTLY, NOT_AVAILABLE, AT_MAX }

    public record Option(Long employeeId, String name, List<Skill> skills, State state, List<Ranges.Range> availability,
                         boolean submitted, int planned, int cap, LocalTime suggestedStart, LocalTime suggestedEnd,
                         boolean fillsGap, List<String> warnings, boolean removed, ShiftRequest.Status request) {
    }

    public record DayEditView(ScheduleWeek week, DayColumn day, LocalDate previous, LocalDate next, boolean running,
                              List<LocalTime> starts, List<LocalTime> ends, List<String> warnings, List<Option> options,
                              boolean past) {
    }

    public enum Mode { ADD, CHANGE, MOVE, REPLACE }

    public record ArrangeView(ScheduleWeek week, Mode mode, Long employeeId, String name, LocalDate date, Long shiftId,
                              String replacedName, LocalDate fromDate, LocalTime fromStart, LocalTime fromEnd,
                              List<Ranges.Range> availability, boolean submitted, int plannedElsewhere, int cap,
                              boolean alreadyWorks, LocalTime start, LocalTime end, List<LocalTime> starts,
                              List<LocalTime> ends) {
    }

    @Transactional(readOnly = true)
    public ArrangeView arrange(Long weekId, Long employeeId, LocalDate date, Long shiftId) {
        ScheduleWeek week = weeks.findWithOverridesById(weekId)
                .orElseThrow(() -> new NotFoundException("Week " + weekId + " not found"));
        SchedulingInput input = inputFactory.build(week).withLocked(List.of());
        DayPlan day = input.day(date).orElseThrow(() -> new NotFoundException("Date outside week"));
        EmployeeData person = input.employeesById().get(String.valueOf(employeeId));
        if (person == null) {
            throw new NotFoundException("Employee " + employeeId + " not found");
        }
        List<ShiftAssignment> stored = assignments.findByWeekIdOrderByDateAscStartTimeAsc(weekId);
        ShiftAssignment dragged = shiftId == null ? null : stored.stream().filter(a -> a.getId().equals(shiftId)).findFirst()
                .orElseThrow(() -> new NotFoundException("Shift " + shiftId + " not found"));
        Mode mode = dragged == null ? Mode.ADD
                : !dragged.getEmployeeId().equals(employeeId) ? Mode.REPLACE
                : dragged.getDate().equals(date) ? Mode.CHANGE : Mode.MOVE;
        if (mode == Mode.REPLACE && !dragged.getDate().equals(date)) {
            throw new NotFoundException("Shift " + shiftId + " is on another day");
        }

        List<Shift> others = stored.stream().filter(a -> a != dragged).map(ScheduleEditService::shift).toList();
        DayGrid grid = new DayGrid(day, input.settings().slotMinutes());
        List<LocalTime> starts = grid.slots().stream().map(DayGrid.Slot::start).toList();
        List<LocalTime> ends = grid.slots().stream().map(DayGrid.Slot::end).toList();
        List<Ranges.Range> available = person.submitted() ? Ranges.merged(person, date) : List.of();
        List<Gap> gaps = CoverageCheck.gaps(input, others).stream().filter(g -> g.date().equals(date)).toList();
        Option option = option(input, day, grid, others, gaps, person, List.of(), false, null);

        LocalTime start = option.suggestedStart();
        LocalTime end = option.suggestedEnd();
        if (dragged != null) {
            LocalTime oldStart = dragged.getStartTime();
            LocalTime oldEnd = dragged.getEndTime();
            boolean fits = starts.contains(oldStart) && ends.contains(oldEnd);
            if (mode == Mode.CHANGE || fits && (available.isEmpty() || start == null
                    || available.stream().anyMatch(r -> r.contains(oldStart, oldEnd)))) {
                start = oldStart;
                end = oldEnd;
            } else if (mode == Mode.MOVE) {
                Optional<Ranges.Range> sameLength = keepLength(available, oldStart, dragged.minutes())
                        .filter(r -> starts.contains(r.start()) && ends.contains(r.end()));
                if (sameLength.isPresent()) {
                    start = sameLength.get().start();
                    end = sameLength.get().end();
                }
            }
        }
        EmployeeData replaced = mode == Mode.REPLACE
                ? input.employeesById().get(String.valueOf(dragged.getEmployeeId())) : null;
        return new ArrangeView(week, mode, employeeId, person.name(), date, shiftId, replaced == null ? null : replaced.name(),
                dragged == null ? null : dragged.getDate(), dragged == null ? null : dragged.getStartTime(),
                dragged == null ? null : dragged.getEndTime(), available, person.submitted(), option.planned(), option.cap(),
                others.stream().anyMatch(s -> s.employeeId().equals(person.id()) && s.date().equals(date)),
                start == null ? starts.getFirst() : start, end == null ? ends.getLast() : end, starts, ends);
    }

    static Optional<Ranges.Range> keepLength(List<Ranges.Range> available, LocalTime wantedStart, int minutes) {
        return available.stream().filter(r -> r.minutes() >= minutes).map(r -> {
            LocalTime latest = r.end().minusMinutes(minutes);
            LocalTime start = wantedStart.isBefore(r.start()) ? r.start() : wantedStart.isAfter(latest) ? latest : wantedStart;
            return new Ranges.Range(start, start.plusMinutes(minutes));
        }).min(Comparator.comparing(r -> Math.abs(Duration.between(wantedStart, r.start()).toMinutes())));
    }

    @Transactional(readOnly = true)
    public DayEditView view(Long weekId, LocalDate date) {
        ScheduleWeek week = weeks.findWithOverridesById(weekId)
                .orElseThrow(() -> new NotFoundException("Week " + weekId + " not found"));
        ScheduleViewService.DraftView draft = views.draft(weekId);
        DayColumn column = draft.days().stream().filter(d -> d.date().equals(date)).findFirst()
                .orElseThrow(() -> new NotFoundException("Date outside week"));
        SchedulingInput input = inputFactory.build(week).withLocked(List.of());
        DayPlan day = input.day(date).orElseThrow();
        DayGrid grid = new DayGrid(day, input.settings().slotMinutes());
        List<Shift> shifts = assignments.findByWeekIdOrderByDateAscStartTimeAsc(weekId).stream()
                .map(ScheduleEditService::shift).toList();
        Set<String> working = shifts.stream().filter(s -> s.date().equals(date)).map(Shift::employeeId).collect(Collectors.toSet());
        Set<String> workingThisWeek = shifts.stream().map(Shift::employeeId).collect(Collectors.toSet());
        List<String> warnings = validator.validate(input, shifts).stream()
                .filter(v -> date.equals(v.date()) || v.date() == null && working.contains(v.employeeId()))
                .filter(v -> workingThisWeek.contains(v.employeeId()))
                .map(Violation::message).toList();

        List<Gap> gaps = CoverageCheck.gaps(input, shifts).stream().filter(g -> g.date().equals(date)).toList();
        Set<Long> removed = removals.findByWeekId(weekId).stream().filter(r -> r.getDate().equals(date))
                .map(ShiftRemoval::getEmployeeId).collect(Collectors.toSet());
        Map<Long, ShiftRequest.Status> asked = new HashMap<>();
        requests.findByWeekIdAndDateOrderByIdAsc(weekId, date).forEach(r -> asked.put(r.getEmployeeId(), r.getStatus()));
        Map<Long, Employee> byId = employees.findAllForOverview().stream().collect(Collectors.toMap(Employee::getId, e -> e));

        List<Option> options = new ArrayList<>();
        for (EmployeeData e : input.employees()) {
            if (e.active() && !working.contains(e.id())) {
                Long id = Long.valueOf(e.id());
                options.add(option(input, day, grid, shifts, gaps, e, byId.get(id).sortedSkills(), removed.contains(id), asked.get(id)));
            }
        }
        options.sort(Comparator.comparing(Option::state).thenComparing(o -> !o.fillsGap()).thenComparing(Option::planned)
                .thenComparing(Option::name));
        return new DayEditView(week, column, previous(week, date), next(week, date), draft.running(),
                grid.slots().stream().map(DayGrid.Slot::start).toList(), grid.slots().stream().map(DayGrid.Slot::end).toList(),
                warnings, options, date.isBefore(LocalDate.now(clock)));
    }

    private Option option(SchedulingInput input, DayPlan day, DayGrid grid, List<Shift> shifts, List<Gap> gaps,
                          EmployeeData e, List<Skill> skills, boolean removed, ShiftRequest.Status request) {
        Settings s = input.settings();
        int planned = shifts.stream().filter(x -> x.employeeId().equals(e.id())).mapToInt(Shift::minutes).sum();
        int cap = e.weeklyCapMinutes(s);
        int longest = Math.min(Math.min(s.maxShiftMinutes(), s.maxMinutesPerDay()), cap - planned);
        List<Ranges.Range> available = e.submitted() ? Ranges.merged(e, day.date()) : List.of();
        List<DayGrid.Slot> missing = missing(grid, gaps, e);

        List<Ranges.Range> usable = Ranges.usable(e, day, s.minShiftMinutes());
        List<Ranges.Range> candidates = !e.submitted() || available.isEmpty()
                ? List.of(new Ranges.Range(day.opensAt(), day.closesAt()))
                : usable.isEmpty() ? available : usable;
        Ranges.Range best = null;
        boolean bestFills = false;
        for (Ranges.Range candidate : candidates) {
            Ranges.Range suggestion = suggest(grid, candidate, missing, s, longest);
            boolean fills = suggestion != null && missing.stream().anyMatch(m -> suggestion.contains(m.start(), m.end()));
            if (suggestion != null && (best == null || fills && !bestFills)) {
                best = suggestion;
                bestFills = fills;
            }
        }

        List<String> warnings = List.of();
        State state;
        if (longest < Math.min(s.minShiftMinutes(), s.slotMinutes()) || best == null && !available.isEmpty() && longest < s.minShiftMinutes()) {
            state = State.AT_MAX;
        } else if (available.isEmpty()) {
            state = State.NOT_AVAILABLE;
        } else if (best == null) {
            state = State.NOT_AVAILABLE;
            best = suggest(grid, new Ranges.Range(day.opensAt(), day.closesAt()), missing, s, longest);
        } else {
            Shift shift = new Shift(e.id(), day.date(), best.start(), best.end());
            List<Shift> after = new ArrayList<>(shifts);
            after.add(shift);
            warnings = ScheduleEditService.warnings(validator, input, shifts, after, shift);
            state = warnings.isEmpty() ? State.AVAILABLE : State.PARTLY;
        }
        return new Option(Long.valueOf(e.id()), e.name(), skills, state, available, e.submitted(), planned, cap,
                best == null ? null : best.start(), best == null ? null : best.end(), bestFills, warnings, removed, request);
    }

    private static List<DayGrid.Slot> missing(DayGrid grid, List<Gap> gaps, EmployeeData e) {
        return grid.slots().stream().filter(slot -> gaps.stream().anyMatch(g -> switch (g.kind()) {
            case NOT_ENOUGH_PEOPLE -> !slot.start().isBefore(g.start()) && !slot.end().isAfter(g.end());
            case MISSING_SKILL -> !slot.start().isBefore(g.start()) && !slot.end().isAfter(g.end()) && e.hasSkill(g.skill());
            case NO_OPENER -> slot.index() == grid.first().index() && e.hasSkill(g.skill());
            case NO_CLOSER -> slot.index() == grid.last().index() && e.hasSkill(g.skill());
        })).toList();
    }

    private static Ranges.Range suggest(DayGrid grid, Ranges.Range range, List<DayGrid.Slot> missing, Settings settings,
                                        int longest) {
        int minMinutes = Math.min(settings.usualMinShiftMinutes(), longest);
        List<DayGrid.Slot> inside = grid.slots().stream().filter(s -> range.contains(s.start(), s.end())).toList();
        if (inside.isEmpty()) {
            return null;
        }
        int lowest = inside.getFirst().index();
        int highest = inside.getLast().index();
        int from = lowest;
        int to = highest;
        List<Integer> wanted = missing.stream().map(DayGrid.Slot::index).filter(i -> i >= lowest && i <= highest).toList();
        if (!wanted.isEmpty()) {
            from = wanted.getFirst();
            to = from;
            while (wanted.contains(to + 1)) {
                to++;
            }
            while (minutes(grid, from, to) < minMinutes && to < highest) {
                to++;
            }
            while (minutes(grid, from, to) < minMinutes && from > lowest) {
                from--;
            }
        }
        int maxMinutes = wanted.isEmpty() ? Math.min(settings.usualMaxShiftMinutes(), longest) : longest;
        boolean endsAtClosing = !wanted.isEmpty() && wanted.contains(to) && to == grid.last().index() && from != wanted.getFirst();
        while (minutes(grid, from, to) > maxMinutes) {
            if (from == to) {
                return null;
            }
            if (endsAtClosing) {
                from++;
            } else {
                to--;
            }
        }
        return new Ranges.Range(grid.slots().get(from).start(), grid.slots().get(to).end());
    }

    private static int minutes(DayGrid grid, int from, int to) {
        return grid.slots().subList(from, to + 1).stream().mapToInt(DayGrid.Slot::minutes).sum();
    }

    private static LocalDate previous(ScheduleWeek week, LocalDate date) {
        return date.equals(week.getWeekStart()) ? null : date.minusDays(1);
    }

    private static LocalDate next(ScheduleWeek week, LocalDate date) {
        return date.equals(week.weekEnd()) ? null : date.plusDays(1);
    }
}
