package be.store.scheduler.auth;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record InviteForm(
        @NotBlank(message = "{validation.password.required}")
        @Size(min = PasswordRules.MIN_LENGTH, max = PasswordRules.MAX_LENGTH, message = "{validation.password.length}")
        String password,
        String repeatPassword,
        Boolean privacyAccepted) {

    public static InviteForm empty() {
        return new InviteForm("", "", false);
    }

    public boolean passwordsMatch() {
        return password != null && password.equals(repeatPassword);
    }

    @AssertTrue(message = "{validation.privacy.required}")
    public boolean isPrivacyConfirmed() {
        return Boolean.TRUE.equals(privacyAccepted);
    }
}
