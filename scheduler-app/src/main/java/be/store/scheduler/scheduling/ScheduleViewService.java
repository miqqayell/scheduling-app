package be.store.scheduler.scheduling;

import be.store.scheduler.employee.Skill;
import be.store.scheduler.employee.SkillRepository;
import be.store.scheduler.schedule.ShiftAssignment;
import be.store.scheduler.schedule.ShiftAssignmentRepository;
import be.store.scheduler.scheduling.cli.SchedulePrinter;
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
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class ScheduleViewService {

    private final GenerationService generation;
    private final ShiftAssignmentRepository assignments;
    private final SkillRepository skills;
    private final JsonMapper json;
    private final HardConstraintValidator validator = new HardConstraintValidator();

    public ScheduleViewService(GenerationService generation, ShiftAssignmentRepository assignments,
                               SkillRepository skills, JsonMapper json) {
        this.generation = generation;
        this.assignments = assignments;
        this.skills = skills;
        this.json = json;
    }

    public record Card(Long id, Long employeeId, String name, LocalTime start, LocalTime end, List<Skill> skills, boolean preferred, boolean locked,
                       boolean changed, int minutes) {
    }

    public record Cell(LocalTime start, LocalTime end, int needed, int planned, List<String> missingSkills) {

        public String state() {
            return planned < needed ? "missing" : !missingSkills.isEmpty() ? "skill" : planned > needed ? "extra" : "ok";
        }
    }

    public record DayColumn(LocalDate date, LocalTime opensAt, LocalTime closesAt, List<Card> cards, List<Cell> cells,
                            List<String> gaps) {
    }

    public record DayFit(LocalDate date, String state, List<Ranges.Range> times, boolean allDay) {
    }

    public record PersonRow(Long employeeId, List<DayFit> fits, String name, List<Skill> skills, boolean core, int planned, int available, int cap,
                            Integer min, int preferredUsed, int shifts) {

        public boolean belowMin() {
            return min != null && planned < Math.min(min, cap) && available > planned;
        }
    }

    public record Note(String severity, String message) {
    }

    public record Rules(int slotMinutes, int minShift, int maxShift, int usualMin, int usualMax, int maxWeek, int maxDay, int minRest,
                        int maxDaysInRow, String openingSkill, String closingSkill, List<String> neededSkills) {
    }

    public record DraftView(Optional<SolverRun> run, boolean running, boolean hasShifts, List<DayColumn> days,
                            List<PersonRow> people, List<String> gaps, List<Note> notes, List<String> violations,
                            int plannedMinutes, int neededMinutes, Rules rules) {

        public List<PersonRow> peopleByName() {
            return people.stream().sorted(Comparator.comparing(PersonRow::name)).toList();
        }

        public boolean fullyCovered() {
            return hasShifts && gaps.isEmpty();
        }
    }

    @Transactional(readOnly = true)
    public DraftView draft(Long weekId) {
        SchedulingInput input = generation.currentInput(weekId);
        Optional<SolverRun> run = generation.latest(weekId);
        List<ShiftAssignment> stored = assignments.findByWeekIdOrderByDateAscStartTimeAsc(weekId);
        List<Shift> shifts = stored.stream()
                .map(a -> new Shift(String.valueOf(a.getEmployeeId()), a.getDate(), a.getStartTime(), a.getEndTime()))
                .toList();
        Map<String, EmployeeData> people = input.employeesById();
        Map<String, Skill> skillByCode = new HashMap<>();
        skills.findAll().forEach(s -> skillByCode.put(s.getCode(), s));
        Settings s = input.settings();

        List<Gap> gaps = CoverageCheck.gaps(input, shifts);
        List<DayColumn> days = new ArrayList<>();
        for (DayPlan day : input.days()) {
            DayGrid grid = new DayGrid(day, s.slotMinutes());
            List<Card> cards = new ArrayList<>();
            for (ShiftAssignment a : stored) {
                if (!a.getDate().equals(day.date())) {
                    continue;
                }
                EmployeeData e = people.get(String.valueOf(a.getEmployeeId()));
                String name = e == null ? "#" + a.getEmployeeId() : e.name();
                List<Skill> own = e == null ? List.of() : skillsOf(e, skillByCode);
                boolean preferred = e != null && Ranges.preferred(e, a.getDate(), a.getStartTime(), a.getEndTime());
                cards.add(new Card(a.getId(), a.getEmployeeId(), name, a.getStartTime(), a.getEndTime(), own, preferred, a.isLocked(), a.isChangedAfterPublish(), a.minutes()));
            }
            cards.sort(Comparator.comparing(Card::start).thenComparing(Card::end));
            List<Shift> dayShifts = shifts.stream().filter(x -> x.date().equals(day.date())).toList();
            List<Cell> cells = new ArrayList<>();
            for (DayGrid.Slot slot : grid.slots()) {
                int planned = (int) shifts.stream()
                        .filter(x -> x.date().equals(day.date()) && x.covers(slot.start(), slot.end())).count();
                cells.add(new Cell(slot.start(), slot.end(), slot.needed(), planned,
                        slot.skills().stream().filter(k -> !CoverageCheck.present(k, slot, dayShifts, people))
                                .map(input::skillName).toList()));
            }
            List<String> dayGaps = gaps.stream().filter(g -> g.date().equals(day.date()))
                    .map(g -> SchedulePrinter.describe(input, g)).toList();
            days.add(new DayColumn(day.date(), day.opensAt(), day.closesAt(), cards, cells, dayGaps));
        }

        List<PersonRow> rows = new ArrayList<>();
        for (EmployeeData e : input.employees()) {
            List<Shift> own = shifts.stream().filter(x -> x.employeeId().equals(e.id())).toList();
            int planned = own.stream().mapToInt(Shift::minutes).sum();
            int preferredUsed = own.stream()
                    .filter(x -> Ranges.preferred(e, x.date(), x.start(), x.end())).mapToInt(Shift::minutes).sum();
            int available = e.submitted() ? input.days().stream()
                    .mapToInt(d -> Ranges.usable(e, d, s.minShiftMinutes()).stream().mapToInt(Ranges.Range::minutes).sum())
                    .sum() : 0;
            rows.add(new PersonRow(Long.valueOf(e.id()), input.days().stream().map(d -> fit(e, d, own)).toList(), e.name(), skillsOf(e, skillByCode), e.coreStaff(), planned, available,
                    e.weeklyCapMinutes(s), e.minMinutesPerWeek(), preferredUsed, own.size()));
        }
        rows.sort(Comparator.comparing(PersonRow::planned).reversed().thenComparing(PersonRow::name));

        List<Note> notes = run.map(SolverRun::getDiagnostics).map(this::notes).orElse(List.of());
        List<String> violations = validator.validate(input.withLocked(List.of()), shifts).stream().map(Violation::message).toList();
        int needed = input.days().stream().mapToInt(d -> new DayGrid(d, s.slotMinutes()).neededMinutes()).sum();
        String opening = input.days().isEmpty() ? null : input.days().getFirst().openingSkill();
        String closing = input.days().isEmpty() ? null : input.days().getFirst().closingSkill();
        Rules rules = new Rules(s.slotMinutes(), s.minShiftMinutes(), s.maxShiftMinutes(), s.usualMinShiftMinutes(),
                s.usualMaxShiftMinutes(), s.defaultMaxMinutesPerWeek(),
                s.maxMinutesPerDay(), s.minRestMinutes(), s.maxConsecutiveDays(), input.skillName(opening),
                input.skillName(closing), input.days().stream().flatMap(d -> d.needs().stream())
                .map(DayPlan.CoverageNeed::skill).filter(java.util.Objects::nonNull).distinct().map(input::skillName).toList());
        List<String> gapMessages = gaps.stream()
                .map(g -> be.store.scheduler.scheduling.time.Labels.day(g.date()) + " " + SchedulePrinter.describe(input, g))
                .toList();
        return new DraftView(run, run.map(SolverRun::isRunning).orElse(false), !shifts.isEmpty(), days, rows,
                gapMessages, notes, violations, shifts.stream().mapToInt(Shift::minutes).sum(), needed, rules);
    }

    private static DayFit fit(EmployeeData e, DayPlan day, List<Shift> own) {
        Optional<Shift> shift = own.stream().filter(x -> x.date().equals(day.date())).findFirst();
        if (shift.isPresent()) {
            return new DayFit(day.date(), "working", List.of(new Ranges.Range(shift.get().start(), shift.get().end())), false);
        }
        List<Ranges.Range> times = e.submitted() ? Ranges.merged(e, day.date()) : List.of();
        return new DayFit(day.date(), times.isEmpty() ? "none" : "available", times,
                times.stream().anyMatch(r -> r.contains(day.opensAt(), day.closesAt())));
    }

    private List<Note> notes(String diagnosticsJson) {
        if (diagnosticsJson == null) {
            return List.of();
        }
        List<Map<String, Object>> raw = json.readValue(diagnosticsJson, new TypeReference<>() {
        });
        return raw.stream().map(m -> new Note(String.valueOf(m.get("severity")), String.valueOf(m.get("message")))).toList();
    }

    private static List<Skill> skillsOf(EmployeeData e, Map<String, Skill> byCode) {
        return e.skills().stream().map(byCode::get).filter(java.util.Objects::nonNull)
                .sorted(Comparator.comparing(Skill::getId)).toList();
    }
}
