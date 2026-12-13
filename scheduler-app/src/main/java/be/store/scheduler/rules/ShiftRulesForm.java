package be.store.scheduler.rules;

import be.store.scheduler.employee.Hours;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public class ShiftRulesForm {

    @NotNull(message = "{validation.required}")
    @DecimalMin(value = "1", message = "{validation.shiftLength.range}")
    @DecimalMax(value = "12", message = "{validation.shiftLength.range}")
    private BigDecimal minShiftHours;

    @NotNull(message = "{validation.required}")
    @DecimalMin(value = "1", message = "{validation.shiftLength.range}")
    @DecimalMax(value = "12", message = "{validation.shiftLength.range}")
    private BigDecimal maxShiftHours;

    @NotNull(message = "{validation.required}")
    private BigDecimal usualMinShiftHours;

    @NotNull(message = "{validation.required}")
    private BigDecimal usualMaxShiftHours;

    @NotNull(message = "{validation.required}")
    private Integer slotMinutes;

    @NotNull(message = "{validation.required}")
    @Min(value = 0, message = "{validation.staff.range}")
    @Max(value = 20, message = "{validation.staff.range}")
    private Integer baseMinPeople;

    private Long openingSkillId;

    private Long closingSkillId;

    public static ShiftRulesForm of(StoreSettings s) {
        ShiftRulesForm f = new ShiftRulesForm();
        f.minShiftHours = Hours.fromMinutes(s.getMinShiftMinutes());
        f.maxShiftHours = Hours.fromMinutes(s.getMaxShiftMinutes());
        f.usualMinShiftHours = Hours.fromMinutes(s.getUsualMinShiftMinutes());
        f.usualMaxShiftHours = Hours.fromMinutes(s.getUsualMaxShiftMinutes());
        f.slotMinutes = s.getSlotMinutes();
        f.baseMinPeople = s.getBaseMinPeople();
        f.openingSkillId = s.getOpeningSkill() == null ? null : s.getOpeningSkill().getId();
        f.closingSkillId = s.getClosingSkill() == null ? null : s.getClosingSkill().getId();
        return f;
    }

    public BigDecimal getMinShiftHours() {
        return minShiftHours;
    }

    public void setMinShiftHours(BigDecimal minShiftHours) {
        this.minShiftHours = minShiftHours;
    }

    public BigDecimal getMaxShiftHours() {
        return maxShiftHours;
    }

    public void setMaxShiftHours(BigDecimal maxShiftHours) {
        this.maxShiftHours = maxShiftHours;
    }

    public BigDecimal getUsualMinShiftHours() {
        return usualMinShiftHours;
    }

    public void setUsualMinShiftHours(BigDecimal usualMinShiftHours) {
        this.usualMinShiftHours = usualMinShiftHours;
    }

    public BigDecimal getUsualMaxShiftHours() {
        return usualMaxShiftHours;
    }

    public void setUsualMaxShiftHours(BigDecimal usualMaxShiftHours) {
        this.usualMaxShiftHours = usualMaxShiftHours;
    }

    public Integer getSlotMinutes() {
        return slotMinutes;
    }

    public void setSlotMinutes(Integer slotMinutes) {
        this.slotMinutes = slotMinutes;
    }

    public Integer getBaseMinPeople() {
        return baseMinPeople;
    }

    public void setBaseMinPeople(Integer baseMinPeople) {
        this.baseMinPeople = baseMinPeople;
    }

    public Long getOpeningSkillId() {
        return openingSkillId;
    }

    public void setOpeningSkillId(Long openingSkillId) {
        this.openingSkillId = openingSkillId;
    }

    public Long getClosingSkillId() {
        return closingSkillId;
    }

    public void setClosingSkillId(Long closingSkillId) {
        this.closingSkillId = closingSkillId;
    }
}
