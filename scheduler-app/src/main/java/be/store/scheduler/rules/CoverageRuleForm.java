package be.store.scheduler.rules;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.Set;

public class CoverageRuleForm {

    @NotEmpty(message = "{validation.days.required}")
    private Set<DayOfWeek> days = EnumSet.allOf(DayOfWeek.class);

    @NotNull(message = "{validation.required}")
    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime startTime;

    @NotNull(message = "{validation.required}")
    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime endTime;

    @NotNull(message = "{validation.required}")
    @Min(value = 1, message = "{validation.staff.range}")
    @Max(value = 20, message = "{validation.staff.range}")
    private Integer minPeople = 2;

    private Long skillId;

    public static CoverageRuleForm of(CoverageRule rule) {
        CoverageRuleForm form = new CoverageRuleForm();
        form.days = EnumSet.copyOf(rule.getDays());
        form.startTime = rule.getStartTime();
        form.endTime = rule.getEndTime();
        form.minPeople = rule.getMinPeople();
        form.skillId = rule.getSkill() == null ? null : rule.getSkill().getId();
        return form;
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

    public Long getSkillId() {
        return skillId;
    }

    public void setSkillId(Long skillId) {
        this.skillId = skillId;
    }

    public Integer getMinPeople() {
        return minPeople;
    }

    public void setMinPeople(Integer minPeople) {
        this.minPeople = minPeople;
    }
}
