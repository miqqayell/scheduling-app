package be.store.scheduler.auth;

import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class PasswordResetController {

    private final PasswordResetService resetService;

    public PasswordResetController(PasswordResetService resetService) {
        this.resetService = resetService;
    }

    @GetMapping("/forgot-password")
    public String forgotPassword() {
        return "auth/forgot-password";
    }

    @PostMapping("/forgot-password")
    public String requestReset(@RequestParam(defaultValue = "") String email, Model model) {
        if (!email.isBlank() && email.length() <= 254) {
            resetService.requestReset(email);
        }
        model.addAttribute("sent", true);
        return "auth/forgot-password";
    }

    @GetMapping("/reset-password/{token}")
    public String show(@PathVariable String token, Model model) {
        if (!resetService.isUsable(token)) {
            return "auth/link-invalid";
        }
        model.addAttribute("token", token);
        model.addAttribute("form", ResetPasswordForm.empty());
        return "auth/reset-password";
    }

    @PostMapping("/reset-password/{token}")
    public String reset(@PathVariable String token, @Valid @ModelAttribute("form") ResetPasswordForm form,
                        BindingResult binding, Model model) {
        if (!resetService.isUsable(token)) {
            return "auth/link-invalid";
        }
        if (!binding.hasFieldErrors("password") && !form.passwordsMatch()) {
            binding.rejectValue("repeatPassword", "validation.password.mismatch");
        }
        if (binding.hasErrors()) {
            model.addAttribute("token", token);
            return "auth/reset-password";
        }
        try {
            resetService.reset(token, form.password());
        } catch (InvalidTokenException e) {
            return "auth/link-invalid";
        }
        return "redirect:/login?reset";
    }
}
