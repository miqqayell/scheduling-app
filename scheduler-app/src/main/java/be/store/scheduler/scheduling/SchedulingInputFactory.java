package be.store.scheduler.scheduling;

import be.store.scheduler.availability.AvailabilitySlotRepository;
import be.store.scheduler.availability.AvailabilityWeek;
import be.store.scheduler.availability.AvailabilityWeekRepository;
import be.store.scheduler.employee.Employee;
import be.store.scheduler.employee.EmployeeRepository;
import be.store.scheduler.employee.Role;
import be.store.scheduler.employee.Skill;
import be.store.scheduler.employee.SkillRepository;
import be.store.scheduler.rules.CoverageRule;
import be.store.scheduler.rules.CoverageRuleRepository;
import be.store.scheduler.rules.StoreSettings;
import be.store.scheduler.rules.StoreSettingsRepository;
import be.store.scheduler.schedule.DayHours;
import be.store.scheduler.schedule.ScheduleWeek;
import be.store.scheduler.schedule.ShiftAssignment;
import be.store.scheduler.schedule.ShiftAssignmentRepository;
import be.store.scheduler.schedule.ShiftRemovalRepository;
import be.store.scheduler.schedule.StoreCalendar;
import be.store.scheduler.scheduling.model.AvailabilitySlot;
import be.store.scheduler.scheduling.model.DayOff;
import be.store.scheduler.scheduling.model.DayPlan;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.Settings;
import be.store.scheduler.scheduling.model.Shift;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class SchedulingInputFactory {

    private final StoreCalendar calendar;
    private final CoverageRuleRepository coverageRules;
    private final StoreSettingsRepository settings;
    private final EmployeeRepository employees;
    private final AvailabilitySlotRepository slots;
    private final AvailabilityWeekRepository weekStates;
    private final ShiftAssignmentRepository assignments;
    private final SkillRepository skills;
    private final ShiftRemovalRepository removals;

    public SchedulingInputFactory(StoreCalendar calendar, CoverageRuleRepository coverageRules,
                                  StoreSettingsRepository settings, EmployeeRepository employees,
                                  AvailabilitySlotRepository slots, AvailabilityWeekRepository weekStates,
                                  ShiftAssignmentRepository assignments, SkillRepository skills,
                                  ShiftRemovalRepository removals) {
        this.removals = removals;
        this.calendar = calendar;
        this.coverageRules = coverageRules;
        this.settings = settings;
        this.employees = employees;
        this.slots = slots;
        this.weekStates = weekStates;
        this.assignments = assignments;
        this.skills = skills;
    }

    @Transactional(readOnly = true)
    public SchedulingInput build(ScheduleWeek week) {
        LocalDate monday = week.getWeekStart();
        LocalDate sunday = monday.plusDays(6);
        StoreSettings s = settings.current();
        String opening = s.getOpeningSkill() == null ? null : s.getOpeningSkill().getCode();
        String closing = s.getClosingSkill() == null ? null : s.getClosingSkill().getCode();
        List<CoverageRule> rules = coverageRules.findAllByOrderByStartTimeAscIdAsc();

        List<DayPlan> days = new ArrayList<>();
        for (DayHours h : calendar.hoursBetween(monday, sunday).values()) {
            List<DayPlan.CoverageNeed> needs = new ArrayList<>();
            if (s.getBaseMinPeople() > 0) {
                needs.add(new DayPlan.CoverageNeed(h.opensAt(), h.closesAt(), s.getBaseMinPeople()));
            }
            for (CoverageRule rule : rules) {
                if (!rule.appliesTo(h.date().getDayOfWeek())) {
                    continue;
                }
                LocalTime start = rule.getStartTime().isBefore(h.opensAt()) ? h.opensAt() : rule.getStartTime();
                LocalTime end = rule.getEndTime().isAfter(h.closesAt()) ? h.closesAt() : rule.getEndTime();
                if (end.isAfter(start)) {
                    needs.add(new DayPlan.CoverageNeed(start, end, rule.getMinPeople(),
                            rule.getSkill() == null ? null : rule.getSkill().getCode()));
                }
            }
            days.add(new DayPlan(h.date(), h.opensAt(), h.closesAt(), needs, opening, closing));
        }

        Map<Long, List<AvailabilitySlot>> availability = new HashMap<>();
        slots.findByDateBetweenOrderByDateAscStartTimeAsc(monday, sunday).forEach(a ->
                availability.computeIfAbsent(a.getEmployeeId(), k -> new ArrayList<>())
                        .add(new AvailabilitySlot(a.getDate(), a.getStartTime(), a.getEndTime(), a.isPreferred())));
        Set<Long> submitted = weekStates.findForWeek(monday).stream()
                .filter(AvailabilityWeek::isSubmitted).map(AvailabilityWeek::getEmployeeId).collect(Collectors.toSet());

        List<Shift> locked = assignments.findByWeekIdAndLockedTrue(week.getId()).stream()
                .map(a -> new Shift(String.valueOf(a.getEmployeeId()), a.getDate(), a.getStartTime(), a.getEndTime()))
                .toList();
        Set<Long> planned = assignments.findByWeekIdOrderByDateAscStartTimeAsc(week.getId()).stream()
                .map(ShiftAssignment::getEmployeeId).collect(Collectors.toSet());
        List<DayOff> daysOff = removals.findByWeekId(week.getId()).stream()
                .map(r -> new DayOff(String.valueOf(r.getEmployeeId()), r.getDate())).toList();

        List<EmployeeData> people = new ArrayList<>();
        for (Employee e : employees.findAllForOverview()) {
            List<AvailabilitySlot> own = availability.getOrDefault(e.getId(), List.of());
            boolean relevant = planned.contains(e.getId()) || e.isActive() && (e.getRole() != Role.ADMIN || !own.isEmpty());
            if (!relevant) {
                continue;
            }
            people.add(new EmployeeData(String.valueOf(e.getId()), e.fullName(),
                    e.getSkills().stream().map(Skill::getCode).collect(Collectors.toSet()),
                    e.getMinMinutesPerWeek(), e.getMaxMinutesPerWeek(), e.isCoreStaff(), e.isActive(),
                    submitted.contains(e.getId()), 0, own));
        }

        Map<String, String> skillNames = new HashMap<>();
        skills.findAll().forEach(k -> skillNames.put(k.getCode(), k.getLabel()));

        Settings solverSettings = new Settings(s.getSlotMinutes(), s.getMinShiftMinutes(), s.getMaxShiftMinutes(),
                s.getUsualMinShiftMinutes(), s.getUsualMaxShiftMinutes(), s.getDefaultMaxMinutesPerWeek(), s.getMaxMinutesPerDay(),
                s.getMinRestMinutes(), s.getMaxConsecutiveDays(),
                s.getSolverTimeLimitSeconds(), 0,
                new Settings.Weights(100, 2, 8, 2, s.getWeightMinHoursShortfall(), s.getWeightFairnessDeviation(),
                        s.getWeightPreferredSlot()));
        Set<String> known = people.stream().map(EmployeeData::id).collect(Collectors.toSet());
        return new SchedulingInput(days, people, locked, daysOff.stream().filter(d -> known.contains(d.employeeId())).toList(),
                skillNames, solverSettings);
    }
}
