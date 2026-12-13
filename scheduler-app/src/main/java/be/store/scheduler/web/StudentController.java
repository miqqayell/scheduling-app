package be.store.scheduler.web;

import be.store.scheduler.auth.CurrentUser;
import be.store.scheduler.availability.AvailabilityReminderService;
import be.store.scheduler.common.BusinessRuleException;
import be.store.scheduler.schedule.MyShiftsService;
import be.store.scheduler.schedule.ShiftRequestService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;

@Controller
public class StudentController {

    private final MyShiftsService myShifts;
    private final ShiftRequestService requests;
    private final AvailabilityReminderService reminders;

    public StudentController(MyShiftsService myShifts, ShiftRequestService requests,
                             AvailabilityReminderService reminders) {
        this.reminders = reminders;
        this.myShifts = myShifts;
        this.requests = requests;
    }

    @GetMapping("/my-shifts")
    public String myShifts(@AuthenticationPrincipal CurrentUser user,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate week,
                           Model model) {
        model.addAttribute("week", myShifts.week(user.id(), week).orElse(null));
        return "student/my-shifts";
    }

    @GetMapping("/notifications")
    public String notifications(@AuthenticationPrincipal CurrentUser user, Model model) {
        model.addAttribute("requests", requests.forEmployee(user.id()));
        model.addAttribute("reminders", reminders.openFor(user.id()));
        return "student/notifications";
    }

    @PostMapping("/requests/{id}/accept")
    public String accept(@PathVariable Long id, @AuthenticationPrincipal CurrentUser user, RedirectAttributes redirect) {
        return answer(id, user, true, redirect);
    }

    @PostMapping("/requests/{id}/decline")
    public String decline(@PathVariable Long id, @AuthenticationPrincipal CurrentUser user, RedirectAttributes redirect) {
        return answer(id, user, false, redirect);
    }

    private String answer(Long id, CurrentUser user, boolean accept, RedirectAttributes redirect) {
        try {
            requests.answer(id, user.id(), accept);
            Flash.success(redirect, accept ? "request.flash.accepted" : "request.flash.declined", "");
        } catch (BusinessRuleException e) {
            Flash.error(redirect, e.messageKey());
        }
        return "redirect:/notifications";
    }
}
