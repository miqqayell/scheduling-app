package be.store.scheduler.audit;

import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;

@Controller
public class AuditLogController {

    private final AuditLogViewService views;

    public AuditLogController(AuditLogViewService views) {
        this.views = views;
    }

    @GetMapping("/admin/log")
    public String log(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate week,
                      @RequestParam(required = false) AuditCategory type,
                      @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("rows", views.page(week, type, page, LocaleContextHolder.getLocale()));
        model.addAttribute("weeks", views.weekOptions());
        model.addAttribute("types", AuditCategory.values());
        model.addAttribute("selectedWeek", week);
        model.addAttribute("selectedType", type);
        return "admin/log";
    }
}
