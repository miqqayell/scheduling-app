package be.store.scheduler.availability;

import be.store.scheduler.auth.CurrentUser;
import be.store.scheduler.availability.AvailabilityService.Actor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.time.LocalTime;

@Controller
@RequestMapping("/availability")
public class StudentAvailabilityController {

    private static final String BASE = "/availability";

    private final AvailabilityWebHandler handler;
    private final AvailabilityService service;

    public StudentAvailabilityController(AvailabilityWebHandler handler, AvailabilityService service) {
        this.handler = handler;
        this.service = service;
    }

    @GetMapping
    public String page(@AuthenticationPrincipal CurrentUser user, @RequestParam(required = false) String month, Model model) {
        handler.month(model, user.id(), AvailabilityWebHandler.parseMonth(month), false, BASE);
        return "student/availability";
    }

    @GetMapping("/day/{date}/sheet")
    public String sheet(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                        @AuthenticationPrincipal CurrentUser user, @RequestParam(required = false) String month,
                        Model model) {
        return handler.sheet(model, user.id(), date, false, BASE, month);
    }

    @PostMapping("/day/{date}")
    public String add(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                      @RequestParam(required = false) @DateTimeFormat(pattern = "HH:mm") LocalTime start,
                      @RequestParam(required = false) @DateTimeFormat(pattern = "HH:mm") LocalTime end,
                      @RequestParam(defaultValue = "false") boolean preferred,
                      @RequestParam(defaultValue = "false") boolean repeat,
                      @RequestParam(required = false) String month,
                      @AuthenticationPrincipal CurrentUser user, Model model,
                      HttpServletRequest request, HttpServletResponse response) {
        return handler.addRange(model, request, response, Actor.self(user.id()), user.id(), date, start, end,
                preferred, repeat, BASE, month);
    }

    @PostMapping("/day/{date}/all-day")
    public String allDay(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                         @RequestParam(defaultValue = "false") boolean preferred,
                         @RequestParam(required = false) String month,
                         @AuthenticationPrincipal CurrentUser user, Model model, HttpServletRequest request) {
        return handler.act(model, request, user.id(), date, false, BASE, month,
                () -> service.setAllDay(Actor.self(user.id()), user.id(), date, preferred));
    }

    @PostMapping("/day/{date}/unavailable")
    public String unavailable(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                              @RequestParam(required = false) String month,
                              @AuthenticationPrincipal CurrentUser user, Model model, HttpServletRequest request) {
        return handler.act(model, request, user.id(), date, false, BASE, month,
                () -> service.markUnavailable(Actor.self(user.id()), user.id(), date));
    }

    @PostMapping("/slot/{id}/delete")
    public String delete(@PathVariable Long id, @RequestParam(required = false) String month,
                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                         @AuthenticationPrincipal CurrentUser user, Model model, HttpServletRequest request) {
        return handler.actOnSlot(model, request, user.id(), false, BASE, month, date,
                () -> service.deleteSlot(Actor.self(user.id()), user.id(), id));
    }



    @PostMapping("/week/{monday}/cannot-work")
    public String cannotWork(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate monday,
                             @RequestParam(required = false) String month,
                             @AuthenticationPrincipal CurrentUser user, Model model, HttpServletRequest request) {
        return handler.act(model, request, user.id(), monday, false, BASE, month,
                () -> service.cannotWorkWeek(Actor.self(user.id()), user.id(), monday));
    }

    @PostMapping("/week/{monday}/submit")
    public String submit(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate monday,
                         @RequestParam(required = false) String note, @RequestParam(required = false) String month,
                         @AuthenticationPrincipal CurrentUser user, Model model, HttpServletRequest request) {
        return handler.act(model, request, user.id(), monday, false, BASE, month,
                () -> service.submitWeek(Actor.self(user.id()), user.id(), monday, note));
    }
}
