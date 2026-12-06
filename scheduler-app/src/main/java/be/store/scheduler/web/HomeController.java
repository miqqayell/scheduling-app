package be.store.scheduler.web;

import be.store.scheduler.auth.CurrentUser;
import be.store.scheduler.employee.EmployeeService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

@Controller
public class HomeController {

    private final EmployeeService employeeService;

    public HomeController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    @GetMapping("/")
    public String home(@AuthenticationPrincipal CurrentUser user) {
        if (!employeeService.hasAcceptedPrivacyNotice(user.id())) {
            return "redirect:/privacy?first";
        }
        return user.isAdmin() ? "redirect:/admin" : "redirect:/availability";
    }

    @GetMapping("/privacy")
    public String privacy() {
        return "privacy";
    }

    @PostMapping("/privacy/accept")
    public String acceptPrivacy(@AuthenticationPrincipal CurrentUser user) {
        employeeService.acceptPrivacyNotice(user.id());
        return "redirect:/";
    }
}
