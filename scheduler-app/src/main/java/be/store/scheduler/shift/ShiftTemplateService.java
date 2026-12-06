package be.store.scheduler.shift;

import be.store.scheduler.audit.AuditAction;
import be.store.scheduler.audit.AuditService;
import be.store.scheduler.audit.AuditService.Target;
import be.store.scheduler.common.NotFoundException;
import be.store.scheduler.employee.Skill;
import be.store.scheduler.employee.SkillRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.Errors;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

@Service
public class ShiftTemplateService {

    static final int MAX_DURATION_MINUTES = 16 * 60;

    private final ShiftTemplateRepository templates;
    private final SkillRepository skills;
    private final AuditService audit;
    private final Clock clock;

    public ShiftTemplateService(ShiftTemplateRepository templates, SkillRepository skills, AuditService audit, Clock clock) {
        this.templates = templates;
        this.skills = skills;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ShiftTemplateView> list(Locale locale) {
        return templates.findAllByOrderByStartTimeAscNameAsc().stream().map(t -> toView(t, locale)).toList();
    }

    @Transactional(readOnly = true)
    public ShiftTemplateForm formFor(Long id) {
        return ShiftTemplateForm.of(find(id));
    }

    public void validate(ShiftTemplateForm form, Errors errors) {
        if (form.getStartTime() != null && form.getStartTime().equals(form.getEndTime())) {
            errors.rejectValue("endTime", "validation.time.sameAsStart");
        } else if (form.getStartTime() != null && form.getEndTime() != null) {
            long minutes = java.time.Duration.between(form.getStartTime(), form.getEndTime()).toMinutes();
            if ((minutes <= 0 ? minutes + 24 * 60 : minutes) > MAX_DURATION_MINUTES) {
                errors.rejectValue("endTime", "validation.time.tooLong");
            }
        }
        if (form.getMinStaff() != null && form.getMaxStaff() != null && form.getMinStaff() > form.getMaxStaff()) {
            errors.rejectValue("maxStaff", "validation.staff.maxBelowMin");
        }
        if (form.getMaxStaff() != null) {
            for (Integer count : form.positiveRequirements().values()) {
                if (count > form.getMaxStaff()) {
                    errors.rejectValue("requirements", "validation.requirement.aboveMax");
                    break;
                }
            }
        }
    }

    @Transactional
    public ShiftTemplate create(ShiftTemplateForm form) {
        ShiftTemplate template = new ShiftTemplate(Instant.now(clock));
        apply(template, form);
        templates.save(template);
        audit.record(AuditAction.SHIFT_TEMPLATE_ADDED, target(template), null, snapshot(template));
        return template;
    }

    @Transactional
    public ShiftTemplate update(Long id, ShiftTemplateForm form) {
        ShiftTemplate template = find(id);
        Map<String, Object> before = snapshot(template);
        apply(template, form);
        Map<String, Object> after = snapshot(template);
        if (!before.equals(after)) {
            audit.record(AuditAction.SHIFT_TEMPLATE_UPDATED, target(template), before, after);
        }
        return template;
    }

    @Transactional
    public void delete(Long id) {
        ShiftTemplate template = find(id);
        Map<String, Object> before = snapshot(template);
        templates.delete(template);
        audit.record(AuditAction.SHIFT_TEMPLATE_DELETED, target(template), before, null);
    }

    private void apply(ShiftTemplate template, ShiftTemplateForm form) {
        Set<TemplateRequirement> requirements = new HashSet<>();
        Map<Long, Integer> wanted = form.positiveRequirements();
        if (!wanted.isEmpty()) {
            List<Skill> found = skills.findAllById(wanted.keySet());
            if (found.size() != wanted.size()) {
                throw new NotFoundException("Unknown skill");
            }
            found.forEach(skill -> requirements.add(new TemplateRequirement(skill, wanted.get(skill.getId()))));
        }
        template.update(form.getName(), form.getDays(), form.getStartTime(), form.getEndTime(),
                form.getMinStaff(), form.getMaxStaff(), requirements, Instant.now(clock));
    }

    private static ShiftTemplateView toView(ShiftTemplate t, Locale locale) {
        List<ShiftTemplateView.Requirement> reqs = t.getRequirements().stream()
                .sorted(Comparator.comparing(r -> r.getSkill().getId()))
                .map(r -> new ShiftTemplateView.Requirement(r.getSkill().getCode(), r.getSkill().getLabel(),
                        r.getSkill().getShortLabel(), r.getSkill().getLetter(), r.getMinCount()))
                .toList();
        return new ShiftTemplateView(t.getId(), t.getName(), DaysOfWeek.label(t.getDays(), locale), t.getStartTime(),
                t.getEndTime(), t.crossesMidnight(), t.durationMinutes(), t.getMinStaff(), t.getMaxStaff(), reqs);
    }

    private static Target target(ShiftTemplate t) {
        return new Target("SHIFT_TEMPLATE", String.valueOf(t.getId()), t.getName());
    }

    private static Map<String, Object> snapshot(ShiftTemplate t) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("name", t.getName());
        state.put("days", t.getDays().stream().map(Enum::name).toList());
        state.put("start", t.getStartTime().toString());
        state.put("end", t.getEndTime().toString());
        state.put("minStaff", t.getMinStaff());
        state.put("maxStaff", t.getMaxStaff());
        Map<String, Integer> reqs = new TreeMap<>();
        t.getRequirements().forEach(r -> reqs.put(r.getSkill().getCode(), r.getMinCount()));
        state.put("requires", reqs);
        return state;
    }

    private ShiftTemplate find(Long id) {
        return templates.findById(id).orElseThrow(() -> new NotFoundException("Shift template " + id + " not found"));
    }
}
