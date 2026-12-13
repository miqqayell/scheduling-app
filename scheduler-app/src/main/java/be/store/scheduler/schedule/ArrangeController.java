package be.store.scheduler.schedule;

import be.store.scheduler.common.BusinessRuleException;
import be.store.scheduler.schedule.DayEditViewService.ArrangeView;
import be.store.scheduler.schedule.ScheduleEditService.EditResult;
import be.store.scheduler.web.Flash;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Controller
@RequestMapping("/admin/weeks/{weekId}/arrange")
public class ArrangeController {

    private static final String SHEET = "admin/arrange :: sheet";

    private final DayEditViewService views;
    private final ScheduleEditService edits;

    public ArrangeController(DayEditViewService views, ScheduleEditService edits) {
        this.views = views;
        this.edits = edits;
    }

    @GetMapping
    public String sheet(@PathVariable Long weekId, @RequestParam Long employeeId,
                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                        @RequestParam(required = false) Long shiftId, Model model) {
        show(model, views.arrange(weekId, employeeId, date, shiftId), null, null, List.of(), null);
        return SHEET;
    }

    @PostMapping
    public String save(@PathVariable Long weekId, @RequestParam Long employeeId,
                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                       @RequestParam(required = false) Long shiftId,
                       @RequestParam @DateTimeFormat(pattern = "HH:mm") LocalTime start,
                       @RequestParam @DateTimeFormat(pattern = "HH:mm") LocalTime end,
                       @RequestParam(defaultValue = "false") boolean anyway, Model model, RedirectAttributes redirect,
                       HttpServletResponse response) {
        ArrangeView view = views.arrange(weekId, employeeId, date, shiftId);
        try {
            EditResult result = switch (view.mode()) {
                case ADD -> edits.add(weekId, employeeId, date, start, end, anyway);
                case CHANGE, MOVE -> edits.move(weekId, shiftId, date, start, end, anyway);
                case REPLACE -> edits.replace(weekId, shiftId, employeeId, start, end, anyway);
            };
            if (result.saved()) {
                Flash.success(redirect, "arrange.flash." + view.mode(), view.name());
                return "redirect:/admin/weeks/" + weekId;
            }
            show(model, view, start, end, result.warnings(), null);
        } catch (BusinessRuleException e) {
            show(model, view, start, end, List.of(), e.messageKey());
        }
        response.setHeader("HX-Retarget", "#sheet");
        response.setHeader("HX-Reswap", "innerHTML");
        return SHEET;
    }

    @PostMapping("/{shiftId}/remove")
    public String remove(@PathVariable Long weekId, @PathVariable Long shiftId, RedirectAttributes redirect) {
        try {
            Flash.success(redirect, "edit.flash.removed", edits.remove(weekId, shiftId).fullName());
        } catch (BusinessRuleException e) {
            Flash.error(redirect, e.messageKey());
        }
        return "redirect:/admin/weeks/" + weekId;
    }

    private static void show(Model model, ArrangeView view, LocalTime start, LocalTime end, List<String> warnings, String error) {
        model.addAttribute("view", view);
        model.addAttribute("start", start == null ? view.start() : start);
        model.addAttribute("end", end == null ? view.end() : end);
        model.addAttribute("warnings", warnings);
        model.addAttribute("error", error);
    }
}
