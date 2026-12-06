package be.store.scheduler.employee;

public class DuplicateEmailException extends RuntimeException {

    public DuplicateEmailException(String email) {
        super("An employee with this email already exists: " + email);
    }
}
