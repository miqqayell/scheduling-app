package be.store.scheduler.scheduling.model;

import java.util.Objects;

/** "At least {@code minCount} people with {@code skill} must be on this shift." */
public record SkillRequirement(String skill, int minCount) {

    public SkillRequirement {
        Objects.requireNonNull(skill, "skill");
        if (minCount < 1) {
            throw new IllegalArgumentException("minCount must be >= 1 for skill " + skill);
        }
    }
}
