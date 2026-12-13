package be.store.scheduler.web;

import be.store.scheduler.auth.CurrentUser;
import be.store.scheduler.availability.AvailabilityReminderService;
import be.store.scheduler.schedule.ShiftRequestService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class WebModelAdvice {

    private final ShiftRequestService requests;
    private final AvailabilityReminderService reminders;

    public WebModelAdvice(ShiftRequestService requests, AvailabilityReminderService reminders) {
        this.reminders = reminders;
        this.requests = requests;
    }

    @ModelAttribute("openRequests")
    public long openRequests(@AuthenticationPrincipal CurrentUser user) {
        return user == null || user.isAdmin() ? 0 : requests.openCount(user.id()) + reminders.openFor(user.id()).size();
    }

    @ModelAttribute("currentUser")
    public CurrentUser currentUser(@AuthenticationPrincipal CurrentUser user) {
        return user;
    }

    @ModelAttribute("currentPath")
    public String currentPath(HttpServletRequest request) {
        return request.getRequestURI();
    }
}
