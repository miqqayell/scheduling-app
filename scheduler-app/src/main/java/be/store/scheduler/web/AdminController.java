package be.store.scheduler.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/admin")
public class AdminController {

    @GetMapping
    public String overview() {
        return "admin/overview";
    }

    @GetMapping("/{section:weeks|employees|templates|overtime|log|settings}")
    public String section(@PathVariable String section, Model model) {
        model.addAttribute("section", section);
        return "admin/empty-section";
    }
}
