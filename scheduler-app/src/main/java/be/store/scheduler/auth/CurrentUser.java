package be.store.scheduler.auth;

import be.store.scheduler.employee.Employee;
import be.store.scheduler.employee.Role;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

public final class CurrentUser implements UserDetails, CredentialsContainer {

    private final Long id;
    private final String email;
    private final String firstName;
    private final String shortName;
    private final Role role;
    private final boolean enabled;
    private String passwordHash;

    public CurrentUser(Employee employee) {
        this.id = employee.getId();
        this.email = employee.getEmail();
        this.firstName = employee.getFirstName();
        this.shortName = employee.shortName();
        this.role = employee.getRole();
        this.enabled = employee.canLogIn();
        this.passwordHash = employee.getPasswordHash();
    }

    public Long id() {
        return id;
    }

    public String firstName() {
        return firstName;
    }

    public String shortName() {
        return shortName;
    }

    public Role role() {
        return role;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority(role.authority()));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public void eraseCredentials() {
        passwordHash = null;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof CurrentUser other && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        return "CurrentUser[id=" + id + ", role=" + role + "]";
    }
}
