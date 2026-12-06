package be.store.scheduler.shift;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public class ShiftTemplateForm {

    @NotBlank(message = "{validation.required}")
    @Size(max = 60, message = "{validation.tooLong}")
    private String name = "";

    @NotEmpty(message = "{validation.days.required}")
    private Set<DayOfWeek> days = EnumSet.allOf(DayOfWeek.class);

    @NotNull(message = "{validation.required}")
    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime startTime;

    @NotNull(message = "{validation.required}")
    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime endTime;

    @NotNull(message = "{validation.required}")
    @Min(value = 0, message = "{validation.staff.range}")
    @Max(value = 20, message = "{validation.staff.range}")
    private Integer minStaff = 1;

    @NotNull(message = "{validation.required}")
    @Min(value = 1, message = "{validation.staff.range}")
    @Max(value = 20, message = "{validation.staff.range}")
    private Integer maxStaff = 2;

    private Map<Long, Integer> requirements = new LinkedHashMap<>();

    public static ShiftTemplateForm of(ShiftTemplate t) {
        ShiftTemplateForm form = new ShiftTemplateForm();
        form.name = t.getName();
        form.days = EnumSet.copyOf(t.getDays());
        form.startTime = t.getStartTime();
        form.endTime = t.getEndTime();
        form.minStaff = t.getMinStaff();
        form.maxStaff = t.getMaxStaff();
        t.getRequirements().forEach(r -> form.requirements.put(r.getSkill().getId(), r.getMinCount()));
        return form;
    }

    public Map<Long, Integer> positiveRequirements() {
        Map<Long, Integer> result = new LinkedHashMap<>();
        requirements.forEach((skillId, count) -> {
            if (skillId != null && count != null && count > 0) {
                result.put(skillId, count);
            }
        });
        return result;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Set<DayOfWeek> getDays() {
        return days;
    }

    public void setDays(Set<DayOfWeek> days) {
        this.days = days == null || days.isEmpty() ? EnumSet.noneOf(DayOfWeek.class) : EnumSet.copyOf(days);
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalTime startTime) {
        this.startTime = startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public void setEndTime(LocalTime endTime) {
        this.endTime = endTime;
    }

    public Integer getMinStaff() {
        return minStaff;
    }

    public void setMinStaff(Integer minStaff) {
        this.minStaff = minStaff;
    }

    public Integer getMaxStaff() {
        return maxStaff;
    }

    public void setMaxStaff(Integer maxStaff) {
        this.maxStaff = maxStaff;
    }

    public Map<Long, Integer> getRequirements() {
        return requirements;
    }

    public void setRequirements(Map<Long, Integer> requirements) {
        this.requirements = requirements == null ? new LinkedHashMap<>() : requirements;
    }
}
