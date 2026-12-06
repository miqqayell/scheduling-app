package be.store.scheduler.employee;

import be.store.scheduler.auth.CurrentUser;
import be.store.scheduler.common.BusinessRuleException;
import be.store.scheduler.rules.SettingsService;
import be.store.scheduler.web.Flash;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin")
public class EmployeeAdminController {

    private final EmployeeService employeeService;
    private final SkillService skillService;
    private final SettingsService settingsService;

    public EmployeeAdminController(EmployeeService employeeService, SkillService skillService,
                                   SettingsService settingsService) {
        this.employeeService = employeeService;
        this.skillService = skillService;
        this.settingsService = settingsService;
    }

    @ModelAttribute("roles")
    public Role[] roles() {
        return new Role[]{Role.STUDENT, Role.SENIOR_STUDENT, Role.ADMIN};
    }

    @GetMapping("/employees")
    public String list(Model model) {
        model.addAttribute("form", EmployeeForm.forNew(settingsService.current().getDefaultMaxMinutesPerWeek()));
        return listPage(model);
    }

    @PostMapping("/employees")
    public String create(@Valid @ModelAttribute("form") EmployeeForm form, BindingResult binding, Model model,
                         RedirectAttributes redirect) {
        checkHours(form, binding);
        if (binding.hasErrors()) {
            return listPage(model);
        }
        try {
            Employee employee = employeeService.create(form);
            Flash.success(redirect, "employee.flash.invited", employee.getEmail());
            return "redirect:/admin/employees";
        } catch (DuplicateEmailException e) {
            binding.rejectValue("email", "validation.email.taken");
            return listPage(model);
        }
    }

    @GetMapping("/employees/{id}")
    public String edit(@PathVariable Long id, Model model) {
        Employee employee = employeeService.get(id);
        model.addAttribute("employee", employee);
        model.addAttribute("form", EmployeeForm.of(employee, settingsService.current().getDefaultMaxMinutesPerWeek()));
        model.addAttribute("skills", skillService.all());
        return "admin/employee-edit";
    }

    @PostMapping("/employees/{id}")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("form") EmployeeForm form, BindingResult binding,
                         @AuthenticationPrincipal CurrentUser user, Model model, RedirectAttributes redirect) {
        checkHours(form, binding);
        if (!binding.hasErrors()) {
            try {
                Employee employee = employeeService.update(id, form, user.id());
                Flash.success(redirect, "employee.flash.saved", employee.fullName());
                return "redirect:/admin/employees";
            } catch (DuplicateEmailException e) {
                binding.rejectValue("email", "validation.email.taken");
            } catch (BusinessRuleException e) {
                binding.reject(e.messageKey());
            }
        }
        model.addAttribute("employee", employeeService.get(id));
        model.addAttribute("skills", skillService.all());
        return "admin/employee-edit";
    }

    @PostMapping("/employees/{id}/resend-invite")
    public String resendInvite(@PathVariable Long id, RedirectAttributes redirect) {
        return act(redirect, () -> employeeService.resendInvite(id), "employee.flash.inviteResent", id);
    }

    @PostMapping("/employees/{id}/password-link")
    public String passwordLink(@PathVariable Long id, RedirectAttributes redirect) {
        return act(redirect, () -> employeeService.sendPasswordLink(id), "employee.flash.passwordLink", id);
    }

    @PostMapping("/employees/{id}/deactivate")
    public String deactivate(@PathVariable Long id, @AuthenticationPrincipal CurrentUser user,
                             RedirectAttributes redirect) {
        return act(redirect, () -> employeeService.deactivate(id, user.id()), "employee.flash.deactivated", id);
    }

    @PostMapping("/employees/{id}/reactivate")
    public String reactivate(@PathVariable Long id, RedirectAttributes redirect) {
        return act(redirect, () -> employeeService.reactivate(id), "employee.flash.reactivated", id);
    }

    @PostMapping("/skills")
    public String addSkill(@Valid @ModelAttribute("skillForm") SkillForm skillForm, BindingResult binding,
                           RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            Flash.error(redirect, "skill.error.invalid");
            return "redirect:/admin/employees";
        }
        try {
            Skill skill = skillService.add(skillForm);
            Flash.success(redirect, "skill.flash.added", skill.getLabel());
        } catch (BusinessRuleException e) {
            Flash.error(redirect, e.messageKey());
        }
        return "redirect:/admin/employees";
    }

    private String act(RedirectAttributes redirect, Runnable action, String successKey, Long id) {
        try {
            action.run();
            Flash.success(redirect, successKey, employeeService.get(id).fullName());
        } catch (BusinessRuleException e) {
            Flash.error(redirect, e.messageKey());
        }
        return "redirect:/admin/employees";
    }

    private String listPage(Model model) {
        model.addAttribute("employees", employeeService.listForOverview());
        model.addAttribute("skills", skillService.all());
        if (!model.containsAttribute("skillForm")) {
            model.addAttribute("skillForm", new SkillForm());
        }
        model.addAttribute("defaultMaxMinutes", settingsService.current().getDefaultMaxMinutesPerWeek());
        return "admin/employees";
    }

    private static void checkHours(EmployeeForm form, BindingResult binding) {
        if (!form.minNotAboveMax()) {
            binding.rejectValue("minHoursPerWeek", "validation.hours.minAboveMax");
        }
    }
}
