package be.store.scheduler.rules;

import be.store.scheduler.audit.AuditAction;
import be.store.scheduler.audit.AuditService;
import be.store.scheduler.audit.AuditService.Target;
import be.store.scheduler.common.NotFoundException;
import be.store.scheduler.employee.Hours;
import be.store.scheduler.employee.Skill;
import be.store.scheduler.employee.SkillRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.Errors;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

@Service
public class CoverageService {

    private static final Set<Integer> SLOT_SIZES = Set.of(15, 30, 60);

    private final StoreDayHoursRepository hours;
    private final CoverageRuleRepository rules;
    private final StoreSettingsRepository settings;
    private final SkillRepository skills;
    private final AuditService audit;
    private final Clock clock;

    public CoverageService(StoreDayHoursRepository hours, CoverageRuleRepository rules, StoreSettingsRepository settings,
                           SkillRepository skills, AuditService audit, Clock clock) {
        this.hours = hours;
        this.rules = rules;
        this.settings = settings;
        this.skills = skills;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<StoreDayHours> storeHours() {
        return hours.findAllByOrderByDayOfWeekAsc();
    }

    @Transactional(readOnly = true)
    public Map<DayOfWeek, StoreDayHours> storeHoursByDay() {
        Map<DayOfWeek, StoreDayHours> byDay = new TreeMap<>();
        hours.findAll().forEach(h -> byDay.put(h.getDay(), h));
        return byDay;
    }

    @Transactional(readOnly = true)
    public List<CoverageRule> rules() {
        return rules.findAllByOrderByStartTimeAscIdAsc();
    }

    @Transactional(readOnly = true)
    public CoverageRuleForm ruleForm(Long id) {
        return CoverageRuleForm.of(find(id));
    }

    public void validateHours(StoreHoursForm form, Errors errors) {
        if (form.getDays().size() != 7) {
            errors.reject("validation.required");
            return;
        }
        for (int i = 0; i < form.getDays().size(); i++) {
            StoreHoursForm.Day day = form.getDays().get(i);
            if (day.getOpensAt() == null || day.getClosesAt() == null) {
                errors.rejectValue("days[" + i + "].closesAt", "validation.required");
            } else if (!day.getClosesAt().isAfter(day.getOpensAt())) {
                errors.rejectValue("days[" + i + "].closesAt", "validation.time.endAfterStart");
            }
        }
    }

    @Transactional
    public void updateHours(StoreHoursForm form) {
        Map<String, Object> before = hoursSnapshot();
        for (StoreHoursForm.Day day : form.getDays()) {
            StoreDayHours row = hours.findById(day.getDay().getValue()).orElseThrow();
            row.update(day.getOpensAt(), day.getClosesAt());
        }
        Map<String, Object> after = hoursSnapshot();
        if (!before.equals(after)) {
            audit.record(AuditAction.STORE_HOURS_UPDATED, new Target("STORE_HOURS", "1", "Store hours"), before, after);
        }
    }

    public void validateRule(CoverageRuleForm form, Errors errors) {
        if (form.getStartTime() != null && form.getEndTime() != null && !form.getEndTime().isAfter(form.getStartTime())) {
            errors.rejectValue("endTime", "validation.time.endAfterStart");
        }
    }

    @Transactional
    public CoverageRule addRule(CoverageRuleForm form) {
        CoverageRule rule = new CoverageRule(Instant.now(clock));
        rule.update(form.getDays(), form.getStartTime(), form.getEndTime(), form.getMinPeople(),
                skill(form.getSkillId()), Instant.now(clock));
        rules.save(rule);
        audit.record(AuditAction.COVERAGE_RULE_ADDED, target(rule), null, snapshot(rule));
        return rule;
    }

    @Transactional
    public void updateRule(Long id, CoverageRuleForm form) {
        CoverageRule rule = find(id);
        Map<String, Object> before = snapshot(rule);
        rule.update(form.getDays(), form.getStartTime(), form.getEndTime(), form.getMinPeople(),
                skill(form.getSkillId()), Instant.now(clock));
        Map<String, Object> after = snapshot(rule);
        if (!before.equals(after)) {
            audit.record(AuditAction.COVERAGE_RULE_UPDATED, target(rule), before, after);
        }
    }

    @Transactional
    public void deleteRule(Long id) {
        CoverageRule rule = find(id);
        Map<String, Object> before = snapshot(rule);
        rules.delete(rule);
        audit.record(AuditAction.COVERAGE_RULE_DELETED, target(rule), before, null);
    }

    public void validateShiftRules(ShiftRulesForm form, Errors errors) {
        if (form.getMinShiftHours() != null && form.getMaxShiftHours() != null
                && form.getMinShiftHours().compareTo(form.getMaxShiftHours()) > 0) {
            errors.rejectValue("maxShiftHours", "validation.shiftLength.maxBelowMin");
        } else if (form.getMinShiftHours() != null && form.getMaxShiftHours() != null
                && form.getUsualMinShiftHours() != null && form.getUsualMaxShiftHours() != null) {
            if (form.getUsualMinShiftHours().compareTo(form.getMinShiftHours()) < 0
                    || form.getUsualMinShiftHours().compareTo(form.getUsualMaxShiftHours()) > 0) {
                errors.rejectValue("usualMinShiftHours", "validation.shiftLength.usual");
            }
            if (form.getUsualMaxShiftHours().compareTo(form.getMaxShiftHours()) > 0) {
                errors.rejectValue("usualMaxShiftHours", "validation.shiftLength.usual");
            }
        }
        if (form.getSlotMinutes() != null && !SLOT_SIZES.contains(form.getSlotMinutes())) {
            errors.rejectValue("slotMinutes", "validation.slotMinutes");
        }
    }

    @Transactional
    public void updateShiftRules(ShiftRulesForm form) {
        StoreSettings s = settings.current();
        Map<String, Object> before = shiftRulesSnapshot(s);
        s.updateShiftRules(Hours.toMinutes(form.getMinShiftHours()), Hours.toMinutes(form.getMaxShiftHours()),
                Hours.toMinutes(form.getUsualMinShiftHours()), Hours.toMinutes(form.getUsualMaxShiftHours()),
                form.getSlotMinutes(), form.getBaseMinPeople(), skill(form.getOpeningSkillId()),
                skill(form.getClosingSkillId()), Instant.now(clock));
        Map<String, Object> after = shiftRulesSnapshot(s);
        if (!before.equals(after)) {
            audit.record(AuditAction.SHIFT_RULES_UPDATED, new Target("SETTINGS", "1", "Shift rules"), before, after);
        }
    }

    private Skill skill(Long id) {
        return id == null ? null : skills.findById(id).orElseThrow(() -> new NotFoundException("Unknown skill"));
    }

    private Map<String, Object> hoursSnapshot() {
        Map<String, Object> state = new LinkedHashMap<>();
        hours.findAllByOrderByDayOfWeekAsc().forEach(h -> state.put(h.getDay().name(), h.getOpensAt() + "-" + h.getClosesAt()));
        return state;
    }

    private static Map<String, Object> shiftRulesSnapshot(StoreSettings s) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("minShiftMinutes", s.getMinShiftMinutes());
        state.put("maxShiftMinutes", s.getMaxShiftMinutes());
        state.put("usualMinShiftMinutes", s.getUsualMinShiftMinutes());
        state.put("usualMaxShiftMinutes", s.getUsualMaxShiftMinutes());
        state.put("slotMinutes", s.getSlotMinutes());
        state.put("baseMinPeople", s.getBaseMinPeople());
        state.put("openingSkill", s.getOpeningSkill() == null ? "none" : s.getOpeningSkill().getCode());
        state.put("closingSkill", s.getClosingSkill() == null ? "none" : s.getClosingSkill().getCode());
        return state;
    }

    private static Target target(CoverageRule rule) {
        return new Target("COVERAGE_RULE", String.valueOf(rule.getId()),
                rule.getStartTime() + "–" + rule.getEndTime() + " ≥ " + rule.getMinPeople()
                + (rule.getSkill() == null ? "" : ", " + rule.getSkill().getLabel()));
    }

    private static Map<String, Object> snapshot(CoverageRule rule) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("days", rule.getDays().stream().map(Enum::name).toList());
        state.put("start", rule.getStartTime().toString());
        state.put("end", rule.getEndTime().toString());
        state.put("minPeople", rule.getMinPeople());
        state.put("skill", rule.getSkill() == null ? "none" : rule.getSkill().getLabel());
        return state;
    }

    private CoverageRule find(Long id) {
        return rules.findById(id).orElseThrow(() -> new NotFoundException("Coverage rule " + id + " not found"));
    }
}
