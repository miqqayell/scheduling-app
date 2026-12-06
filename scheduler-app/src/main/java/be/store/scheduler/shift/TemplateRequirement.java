package be.store.scheduler.shift;

import be.store.scheduler.employee.Skill;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

import java.util.Objects;

@Embeddable
public class TemplateRequirement {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "skill_id", nullable = false)
    private Skill skill;

    @Column(name = "min_count", nullable = false)
    private int minCount;

    protected TemplateRequirement() {
    }

    public TemplateRequirement(Skill skill, int minCount) {
        this.skill = skill;
        this.minCount = minCount;
    }

    public Skill getSkill() {
        return skill;
    }

    public int getMinCount() {
        return minCount;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof TemplateRequirement other
                && Objects.equals(skill.getId(), other.skill.getId()) && minCount == other.minCount;
    }

    @Override
    public int hashCode() {
        return Objects.hash(skill.getId(), minCount);
    }
}
