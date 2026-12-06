package be.store.scheduler.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordForm(
        @NotBlank(message = "{validation.password.required}")
        @Size(min = PasswordRules.MIN_LENGTH, max = PasswordRules.MAX_LENGTH, message = "{validation.password.length}")
        String password,
        String repeatPassword) {

    public static ResetPasswordForm empty() {
        return new ResetPasswordForm("", "");
    }

    public boolean passwordsMatch() {
        return password != null && password.equals(repeatPassword);
    }
}
