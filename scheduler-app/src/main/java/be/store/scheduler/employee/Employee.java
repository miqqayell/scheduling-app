package be.store.scheduler.employee;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Entity
@Table(name = "employee")
public class Employee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "first_name", nullable = false, length = 80)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 80)
    private String lastName;

    @Column(nullable = false, length = 254)
    private String email;

    @Column(name = "password_hash", length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "max_minutes_per_week")
    private Integer maxMinutesPerWeek;

    @Column(name = "min_minutes_per_week")
    private Integer minMinutesPerWeek;

    @Column(name = "core_staff", nullable = false)
    private boolean coreStaff;

    @Column(name = "privacy_accepted_at")
    private Instant privacyAcceptedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    @ManyToMany
    @JoinTable(name = "employee_skill",
            joinColumns = @JoinColumn(name = "employee_id"),
            inverseJoinColumns = @JoinColumn(name = "skill_id"))
    private Set<Skill> skills = new HashSet<>();

    protected Employee() {
    }

    public Employee(String firstName, String lastName, String email, Role role, Instant createdAt) {
        this.firstName = firstName.trim();
        this.lastName = lastName.trim();
        this.email = normalizeEmail(email);
        this.role = role;
        this.createdAt = createdAt;
    }

    public static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    public String fullName() {
        return firstName + " " + lastName;
    }

    public String shortName() {
        return lastName.isEmpty() ? firstName : firstName + " " + lastName.charAt(0) + ".";
    }

    public boolean isInvitePending() {
        return passwordHash == null;
    }

    public boolean canLogIn() {
        return active && passwordHash != null;
    }

    public void setPassword(String hash) {
        this.passwordHash = hash;
    }

    public void acceptPrivacyNotice(Instant when) {
        if (privacyAcceptedAt == null) {
            privacyAcceptedAt = when;
        }
    }

    public void deactivate(Instant when) {
        active = false;
        deactivatedAt = when;
    }

    public void reactivate() {
        active = true;
        deactivatedAt = null;
    }

    public void updateDetails(String firstName, String lastName, String email, Role role) {
        this.firstName = firstName.trim();
        this.lastName = lastName.trim();
        this.email = normalizeEmail(email);
        this.role = role;
    }

    public void replaceSkills(Set<Skill> newSkills) {
        skills.clear();
        skills.addAll(newSkills);
    }

    public EmployeeStatus status() {
        if (!active) {
            return EmployeeStatus.DEACTIVATED;
        }
        return passwordHash == null ? EmployeeStatus.INVITE_SENT : EmployeeStatus.ACTIVE;
    }

    public Long getId() {
        return id;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public boolean isActive() {
        return active;
    }

    public Integer getMaxMinutesPerWeek() {
        return maxMinutesPerWeek;
    }

    public void setMaxMinutesPerWeek(Integer maxMinutesPerWeek) {
        this.maxMinutesPerWeek = maxMinutesPerWeek;
    }

    public Integer getMinMinutesPerWeek() {
        return minMinutesPerWeek;
    }

    public void setMinMinutesPerWeek(Integer minMinutesPerWeek) {
        this.minMinutesPerWeek = minMinutesPerWeek;
    }

    public boolean isCoreStaff() {
        return coreStaff;
    }

    public void setCoreStaff(boolean coreStaff) {
        this.coreStaff = coreStaff;
    }

    public Instant getPrivacyAcceptedAt() {
        return privacyAcceptedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getDeactivatedAt() {
        return deactivatedAt;
    }

    public Set<Skill> getSkills() {
        return skills;
    }

    public List<Skill> sortedSkills() {
        return skills.stream().sorted(Comparator.comparing(Skill::getId)).toList();
    }
}
