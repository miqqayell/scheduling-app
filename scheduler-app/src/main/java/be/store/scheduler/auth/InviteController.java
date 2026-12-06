package be.store.scheduler.auth;

import be.store.scheduler.auth.InviteService.InvitePreview;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

import java.util.Optional;

@Controller
public class InviteController {

    private final InviteService inviteService;

    public InviteController(InviteService inviteService) {
        this.inviteService = inviteService;
    }

    @GetMapping("/invite/{token}")
    public String show(@PathVariable String token, Model model) {
        Optional<InvitePreview> preview = inviteService.preview(token);
        if (preview.isEmpty()) {
            return "auth/link-invalid";
        }
        model.addAttribute("token", token);
        model.addAttribute("invite", preview.get());
        model.addAttribute("form", InviteForm.empty());
        return "auth/invite";
    }

    @PostMapping("/invite/{token}")
    public String accept(@PathVariable String token, @Valid @ModelAttribute("form") InviteForm form,
                         BindingResult binding, Model model) {
        Optional<InvitePreview> preview = inviteService.preview(token);
        if (preview.isEmpty()) {
            return "auth/link-invalid";
        }
        if (!binding.hasFieldErrors("password") && !form.passwordsMatch()) {
            binding.rejectValue("repeatPassword", "validation.password.mismatch");
        }
        if (binding.hasErrors()) {
            model.addAttribute("token", token);
            model.addAttribute("invite", preview.get());
            return "auth/invite";
        }
        try {
            inviteService.accept(token, form.password());
        } catch (InvalidTokenException e) {
            return "auth/link-invalid";
        }
        return "redirect:/login?activated";
    }
}
