package be.store.scheduler.employee;

import java.util.Set;

public record NewEmployee(
        String firstName,
        String lastName,
        String email,
        Role role,
        Set<String> skillCodes,
        Integer maxMinutesPerWeek,
        Integer minMinutesPerWeek,
        boolean coreStaff) {

    public NewEmployee {
        skillCodes = skillCodes == null ? Set.of() : Set.copyOf(skillCodes);
    }

    public NewEmployee(String firstName, String lastName, String email, Role role, Set<String> skillCodes,
                       Integer maxMinutesPerWeek) {
        this(firstName, lastName, email, role, skillCodes, maxMinutesPerWeek, null, false);
    }
}
