package be.store.scheduler.employee;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.Set;

public class EmployeeForm {

    @NotBlank(message = "{validation.required}")
    @Size(max = 80, message = "{validation.tooLong}")
    private String firstName = "";

    @NotBlank(message = "{validation.required}")
    @Size(max = 80, message = "{validation.tooLong}")
    private String lastName = "";

    @NotBlank(message = "{validation.required}")
    @Email(message = "{validation.email}")
    @Size(max = 254, message = "{validation.tooLong}")
    private String email = "";

    @NotNull(message = "{validation.required}")
    private Role role = Role.STUDENT;

    private Set<Long> skillIds = new LinkedHashSet<>();

    @NotNull(message = "{validation.required}")
    @DecimalMin(value = "0", message = "{validation.hours.range}")
    @DecimalMax(value = "60", message = "{validation.hours.range}")
    private BigDecimal maxHoursPerWeek;

    @DecimalMin(value = "0", message = "{validation.hours.range}")
    @DecimalMax(value = "60", message = "{validation.hours.range}")
    private BigDecimal minHoursPerWeek;

    private boolean coreStaff;

    public static EmployeeForm forNew(int defaultMaxMinutesPerWeek) {
        EmployeeForm form = new EmployeeForm();
        form.maxHoursPerWeek = Hours.fromMinutes(defaultMaxMinutesPerWeek);
        return form;
    }

    public static EmployeeForm of(Employee e, int defaultMaxMinutesPerWeek) {
        EmployeeForm form = new EmployeeForm();
        form.firstName = e.getFirstName();
        form.lastName = e.getLastName();
        form.email = e.getEmail();
        form.role = e.getRole();
        e.getSkills().forEach(s -> form.skillIds.add(s.getId()));
        form.maxHoursPerWeek = Hours.fromMinutes(e.getMaxMinutesPerWeek() != null
                ? e.getMaxMinutesPerWeek() : defaultMaxMinutesPerWeek);
        form.minHoursPerWeek = e.getMinMinutesPerWeek() == null ? null : Hours.fromMinutes(e.getMinMinutesPerWeek());
        form.coreStaff = e.isCoreStaff();
        return form;
    }

    public boolean minNotAboveMax() {
        return minHoursPerWeek == null || maxHoursPerWeek == null || minHoursPerWeek.compareTo(maxHoursPerWeek) <= 0;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public Set<Long> getSkillIds() {
        return skillIds;
    }

    public void setSkillIds(Set<Long> skillIds) {
        this.skillIds = skillIds == null ? new LinkedHashSet<>() : skillIds;
    }

    public BigDecimal getMaxHoursPerWeek() {
        return maxHoursPerWeek;
    }

    public void setMaxHoursPerWeek(BigDecimal maxHoursPerWeek) {
        this.maxHoursPerWeek = maxHoursPerWeek;
    }

    public BigDecimal getMinHoursPerWeek() {
        return minHoursPerWeek;
    }

    public void setMinHoursPerWeek(BigDecimal minHoursPerWeek) {
        this.minHoursPerWeek = minHoursPerWeek;
    }

    public boolean isCoreStaff() {
        return coreStaff;
    }

    public void setCoreStaff(boolean coreStaff) {
        this.coreStaff = coreStaff;
    }
}
