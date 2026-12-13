package be.store.scheduler.rules;

import be.store.scheduler.common.DaysOfWeek;
import be.store.scheduler.employee.Skill;
import be.store.scheduler.employee.SkillService;
import org.springframework.context.i18n.LocaleContextHolder;
import be.store.scheduler.web.Flash;
import jakarta.validation.Valid;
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
import java.time.LocalTime;
import java.util.List;

@Controller
@RequestMapping("/admin/coverage")
public class CoverageAdminController {

    private final CoverageService coverageService;
    private final SettingsService settingsService;
    private final SkillService skillService;

    public CoverageAdminController(CoverageService coverageService, SettingsService settingsService,
                                   SkillService skillService) {
        this.coverageService = coverageService;
        this.settingsService = settingsService;
        this.skillService = skillService;
    }

    @ModelAttribute("skills")
    public List<Skill> skills() {
        return skillService.all();
    }

    @ModelAttribute("weekDays")
    public DayOfWeek[] weekDays() {
        return DayOfWeek.values();
    }

    @GetMapping
    public String page(Model model) {
        model.addAttribute("hoursForm", StoreHoursForm.of(coverageService.storeHours()));
        model.addAttribute("shiftForm", ShiftRulesForm.of(settingsService.current()));
        return render(model);
    }

    @PostMapping("/hours")
    public String saveHours(@ModelAttribute("hoursForm") StoreHoursForm form, BindingResult binding, Model model,
                            RedirectAttributes redirect) {
        coverageService.validateHours(form, binding);
        if (binding.hasErrors()) {
            model.addAttribute("shiftForm", ShiftRulesForm.of(settingsService.current()));
            return render(model);
        }
        coverageService.updateHours(form);
        Flash.success(redirect, "coverage.flash.hoursSaved", "");
        return "redirect:/admin/coverage";
    }

    @PostMapping("/shift-rules")
    public String saveShiftRules(@Valid @ModelAttribute("shiftForm") ShiftRulesForm form, BindingResult binding,
                                 Model model, RedirectAttributes redirect) {
        coverageService.validateShiftRules(form, binding);
        if (binding.hasErrors()) {
            model.addAttribute("hoursForm", StoreHoursForm.of(coverageService.storeHours()));
            return render(model);
        }
        coverageService.updateShiftRules(form);
        Flash.success(redirect, "coverage.flash.shiftRulesSaved", "");
        return "redirect:/admin/coverage";
    }

    @GetMapping("/rules/new")
    public String newRule(Model model) {
        model.addAttribute("ruleForm", new CoverageRuleForm());
        model.addAttribute("ruleId", null);
        return "admin/coverage-rule";
    }

    @GetMapping("/rules/{id}")
    public String editRule(@PathVariable Long id, Model model) {
        model.addAttribute("ruleForm", coverageService.ruleForm(id));
        model.addAttribute("ruleId", id);
        return "admin/coverage-rule";
    }

    @PostMapping("/rules")
    public String addRule(@Valid @ModelAttribute("ruleForm") CoverageRuleForm form, BindingResult binding,
                          Model model, RedirectAttributes redirect) {
        coverageService.validateRule(form, binding);
        if (binding.hasErrors()) {
            model.addAttribute("ruleId", null);
            return "admin/coverage-rule";
        }
        coverageService.addRule(form);
        Flash.success(redirect, "coverage.flash.ruleSaved", "");
        return "redirect:/admin/coverage";
    }

    @PostMapping("/rules/{id}")
    public String updateRule(@PathVariable Long id, @Valid @ModelAttribute("ruleForm") CoverageRuleForm form,
                             BindingResult binding, Model model, RedirectAttributes redirect) {
        coverageService.validateRule(form, binding);
        if (binding.hasErrors()) {
            model.addAttribute("ruleId", id);
            return "admin/coverage-rule";
        }
        coverageService.updateRule(id, form);
        Flash.success(redirect, "coverage.flash.ruleSaved", "");
        return "redirect:/admin/coverage";
    }

    @PostMapping("/rules/{id}/delete")
    public String deleteRule(@PathVariable Long id, RedirectAttributes redirect) {
        coverageService.deleteRule(id);
        Flash.success(redirect, "coverage.flash.ruleDeleted", "");
        return "redirect:/admin/coverage";
    }

    public record RuleView(Long id, LocalTime start, LocalTime end, String daysLabel, int minPeople, String skill) {
    }

    private String render(Model model) {
        model.addAttribute("rules", coverageService.rules().stream()
                .map(r -> new RuleView(r.getId(), r.getStartTime(), r.getEndTime(),
                        DaysOfWeek.label(r.getDays(), LocaleContextHolder.getLocale()), r.getMinPeople(),
                        r.getSkill() == null ? null : r.getSkill().getLabel()))
                .toList());
        model.addAttribute("settings", settingsService.current());
        return "admin/coverage";
    }
}
