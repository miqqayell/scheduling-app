package be.store.scheduler.rules;

import be.store.scheduler.web.Flash;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.DayOfWeek;

@Controller
@RequestMapping("/admin/settings")
public class SettingsAdminController {

    private final SettingsService settingsService;

    public SettingsAdminController(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @ModelAttribute("weekDays")
    public DayOfWeek[] weekDays() {
        return DayOfWeek.values();
    }

    @GetMapping
    public String show(Model model) {
        model.addAttribute("form", SettingsForm.of(settingsService.current()));
        return "admin/settings";
    }

    @PostMapping
    public String save(@Valid @ModelAttribute("form") SettingsForm form, BindingResult binding,
                       RedirectAttributes redirect) {
        settingsService.validate(form, binding);
        if (binding.hasErrors()) {
            return "admin/settings";
        }
        settingsService.update(form);
        Flash.success(redirect, "settings.flash.saved", "");
        return "redirect:/admin/settings";
    }
}
