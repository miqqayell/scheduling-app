package be.store.scheduler.shift;

import be.store.scheduler.employee.SkillService;
import be.store.scheduler.rules.SettingsService;
import be.store.scheduler.web.Flash;
import jakarta.validation.Valid;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.DayOfWeek;

@Controller
@RequestMapping("/admin/templates")
public class ShiftTemplateAdminController {

    private final ShiftTemplateService templateService;
    private final SkillService skillService;
    private final SettingsService settingsService;

    public ShiftTemplateAdminController(ShiftTemplateService templateService, SkillService skillService,
                                        SettingsService settingsService) {
        this.templateService = templateService;
        this.skillService = skillService;
        this.settingsService = settingsService;
    }

    @ModelAttribute("weekDays")
    public DayOfWeek[] weekDays() {
        return DayOfWeek.values();
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("templates", templateService.list(LocaleContextHolder.getLocale()));
        model.addAttribute("settings", settingsService.current());
        return "admin/templates";
    }

    @GetMapping("/new")
    public String newTemplate(Model model) {
        model.addAttribute("form", new ShiftTemplateForm());
        return formPage(model, null);
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") ShiftTemplateForm form, BindingResult binding, Model model,
                         RedirectAttributes redirect) {
        templateService.validate(form, binding);
        if (binding.hasErrors()) {
            return formPage(model, null);
        }
        ShiftTemplate template = templateService.create(form);
        Flash.success(redirect, "template.flash.added", template.getName());
        return "redirect:/admin/templates";
    }

    @GetMapping("/{id}")
    public String edit(@PathVariable Long id, Model model) {
        model.addAttribute("form", templateService.formFor(id));
        return formPage(model, id);
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("form") ShiftTemplateForm form,
                         BindingResult binding, Model model, RedirectAttributes redirect) {
        templateService.validate(form, binding);
        if (binding.hasErrors()) {
            return formPage(model, id);
        }
        ShiftTemplate template = templateService.update(id, form);
        Flash.success(redirect, "template.flash.saved", template.getName());
        return "redirect:/admin/templates";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        templateService.delete(id);
        Flash.success(redirect, "template.flash.deleted", "");
        return "redirect:/admin/templates";
    }

    private String formPage(Model model, Long id) {
        model.addAttribute("templateId", id);
        model.addAttribute("skills", skillService.all());
        return "admin/template-form";
    }
}
