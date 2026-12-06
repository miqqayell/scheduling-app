package be.store.scheduler.employee;

import be.store.scheduler.audit.AuditAction;
import be.store.scheduler.audit.AuditService;
import be.store.scheduler.audit.AuditService.Target;
import be.store.scheduler.common.BusinessRuleException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class SkillService {

    private final SkillRepository skills;
    private final AuditService audit;

    public SkillService(SkillRepository skills, AuditService audit) {
        this.skills = skills;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<Skill> all() {
        return skills.findAll(Sort.by("id"));
    }

    @Transactional
    public Skill add(SkillForm form) {
        String label = form.getLabel().trim();
        String code = toCode(label);
        if (code.isEmpty()) {
            throw new BusinessRuleException("skill.error.invalid");
        }
        if (skills.findByCode(code).isPresent()) {
            throw new BusinessRuleException("skill.error.duplicate");
        }
        String letter = form.getLetter() == null || form.getLetter().isBlank()
                ? code.substring(0, 1)
                : form.getLetter().trim().toUpperCase(Locale.ROOT);
        String shortLabel = form.getShortLabel() == null || form.getShortLabel().isBlank()
                ? label.substring(0, Math.min(label.length(), 30)) : form.getShortLabel().trim();
        Skill skill = skills.save(new Skill(code, label, shortLabel, letter));
        audit.record(AuditAction.SKILL_ADDED, new Target("SKILL", String.valueOf(skill.getId()), label), null,
                Map.of("code", code, "label", label, "letter", letter));
        return skill;
    }

    static String toCode(String label) {
        String ascii = Normalizer.normalize(label, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return ascii.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
    }
}
