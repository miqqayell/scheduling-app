package be.store.scheduler.scheduling.model;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Everything the solver needs to know about one employee for one week.
 *
 * @param minMinutesPerWeek        soft target (nullable = no minimum)
 * @param maxMinutesPerWeek        personal override of the weekly cap (nullable = use {@link Settings#defaultMaxMinutesPerWeek()})
 * @param approvedOvertimeMinutes  overtime already approved this week; it counts toward the weekly cap
 * @param submitted                false = the employee did not submit availability, so they count as not available
 */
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
        return skills.contains(skill);
    }

    /** Active and submitted availability: only these employees can be scheduled by the solver. */
    public boolean isSchedulable() {
        return active && submitted;
    }

    public int weeklyCapMinutes(Settings settings) {
        int cap = maxMinutesPerWeek != null ? maxMinutesPerWeek : settings.defaultMaxMinutesPerWeek();
        return Math.max(0, cap - approvedOvertimeMinutes);
    }
}
