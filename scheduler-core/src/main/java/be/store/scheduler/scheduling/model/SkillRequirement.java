package be.store.scheduler.scheduling.model;

import java.util.Objects;

public record SkillRequirement(String skill, int minCount) {
    public SkillRequirement {
        Objects.requireNonNull(skill, "skill");
        if (minCount < 1) {
            throw new IllegalArgumentException("minCount must be >= 1 for skill " + skill);
        }
    }
}
