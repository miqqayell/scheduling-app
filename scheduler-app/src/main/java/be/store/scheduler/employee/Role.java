package be.store.scheduler.employee;

public enum Role {
    ADMIN,
    SENIOR_STUDENT,
    STUDENT;

    public String authority() {
        return "ROLE_" + name();
    }
}
