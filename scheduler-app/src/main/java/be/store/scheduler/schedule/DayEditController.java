package be.store.scheduler.schedule;

import be.store.scheduler.auth.CurrentUser;
import be.store.scheduler.common.BusinessRuleException;
import be.store.scheduler.schedule.ScheduleEditService.EditResult;
import be.store.scheduler.web.Flash;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
@RequestMapping("/admin/weeks/{weekId}/days/{date}")
public class DayEditController {

    private final DayEditViewService views;
    private final ScheduleEditService edits;
    private final ShiftRequestService requests;

    public DayEditController(DayEditViewService views, ScheduleEditService edits, ShiftRequestService requests) {
        this.views = views;
        this.edits = edits;
        this.requests = requests;
    }

    public record PendingEdit(String action, Long employeeId, LocalTime start, LocalTime end, List<String> warnings) {
    }

    @GetMapping
    public String page(@PathVariable Long weekId, @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                       Model model) {
        model.addAttribute("view", views.view(weekId, date));
        return "admin/day";
    }

    @PostMapping("/shifts")
    public String add(@PathVariable Long weekId, @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                      @RequestParam Long employeeId, @RequestParam @DateTimeFormat(pattern = "HH:mm") LocalTime start,
                      @RequestParam @DateTimeFormat(pattern = "HH:mm") LocalTime end,
                      @RequestParam(defaultValue = "false") boolean anyway, RedirectAttributes redirect) {
        return save(weekId, date, redirect, "edit.flash.added", base(weekId, date) + "/shifts", employeeId, start, end,
                () -> edits.add(weekId, employeeId, date, start, end, anyway));
    }

    @PostMapping("/shifts/{shiftId}")
    public String change(@PathVariable Long weekId, @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                         @PathVariable Long shiftId, @RequestParam @DateTimeFormat(pattern = "HH:mm") LocalTime start,
                         @RequestParam @DateTimeFormat(pattern = "HH:mm") LocalTime end,
                         @RequestParam(defaultValue = "false") boolean anyway, RedirectAttributes redirect) {
        return save(weekId, date, redirect, "edit.flash.changed", base(weekId, date) + "/shifts/" + shiftId, null, start, end,
                () -> edits.change(weekId, shiftId, start, end, anyway));
    }

    @PostMapping("/shifts/{shiftId}/remove")
    public String remove(@PathVariable Long weekId, @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                         @PathVariable Long shiftId, RedirectAttributes redirect) {
        return act(weekId, date, redirect, "edit.flash.removed", () -> edits.remove(weekId, shiftId).fullName());
    }

    @PostMapping("/shifts/{shiftId}/unlock")
    public String unlock(@PathVariable Long weekId, @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                         @PathVariable Long shiftId, RedirectAttributes redirect) {
        return act(weekId, date, redirect, "edit.flash.unlocked", () -> {
            edits.unlock(weekId, shiftId);
            return "";
        });
    }

    @PostMapping("/removals/{employeeId}/undo")
    public String undoRemoval(@PathVariable Long weekId,
                              @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                              @PathVariable Long employeeId, RedirectAttributes redirect) {
        return act(weekId, date, redirect, "edit.flash.removalUndone", () -> {
            edits.undoRemoval(weekId, employeeId, date);
            return "";
        });
    }

    @PostMapping("/requests")
    public String ask(@PathVariable Long weekId, @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                      @RequestParam Long employeeId, @RequestParam @DateTimeFormat(pattern = "HH:mm") LocalTime start,
                      @RequestParam @DateTimeFormat(pattern = "HH:mm") LocalTime end,
                      @AuthenticationPrincipal CurrentUser user, RedirectAttributes redirect) {
        return act(weekId, date, redirect, "request.flash.sent",
                () -> requests.ask(weekId, employeeId, date, start, end, user.id()).fullName());
    }

    private interface Edit {
        EditResult run();
    }

    private interface Action {
        String run();
    }

    private static String save(Long weekId, LocalDate date, RedirectAttributes redirect, String successKey, String action,
                               Long employeeId, LocalTime start, LocalTime end, Edit edit) {
        try {
            EditResult result = edit.run();
            if (result.saved()) {
                Flash.success(redirect, successKey, "");
            } else {
                redirect.addFlashAttribute("pending", new PendingEdit(action, employeeId, start, end, result.warnings()));
            }
        } catch (BusinessRuleException e) {
            Flash.error(redirect, e.messageKey());
        }
        return "redirect:" + base(weekId, date);
    }

    private static String act(Long weekId, LocalDate date, RedirectAttributes redirect, String successKey, Action action) {
        try {
            Flash.success(redirect, successKey, action.run());
        } catch (BusinessRuleException e) {
            Flash.error(redirect, e.messageKey());
        }
        return "redirect:" + base(weekId, date);
    }

    private static String base(Long weekId, LocalDate date) {
        return "/admin/weeks/" + weekId + "/days/" + date;
    }
}
