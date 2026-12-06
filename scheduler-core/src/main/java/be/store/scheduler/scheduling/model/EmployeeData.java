package be.store.scheduler.scheduling.model;

import java.util.List;
import java.util.Objects;
import java.util.Set;

public record EmployeeData(
        String id,
        String name,
        Set<String> skills,
        Integer minMinutesPerWeek,
        Integer maxMinutesPerWeek,
        boolean coreStaff,
        boolean active,
        boolean submitted,
        int approvedOvertimeMinutes,
        List<AvailabilitySlot> availability) {

    public EmployeeData {
        Objects.requireNonNull(id, "id");
        name = name == null ? id : name;
        skills = skills == null ? Set.of() : Set.copyOf(skills);
        availability = availability == null ? List.of() : List.copyOf(availability);
    }

    public boolean hasSkill(String skill) {
        return skill == null || skills.contains(skill);
    }

    public boolean isSchedulable() {
        return active && submitted;
    }

    public int weeklyCapMinutes(Settings settings) {
        int cap = maxMinutesPerWeek != null ? maxMinutesPerWeek : settings.defaultMaxMinutesPerWeek();
        return Math.max(0, cap - approvedOvertimeMinutes);
    }
}
