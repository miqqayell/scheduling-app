package be.store.scheduler.availability;

import be.store.scheduler.auth.CurrentUser;
import be.store.scheduler.availability.AvailabilityService.Actor;
import be.store.scheduler.employee.EmployeeService;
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
@RequestMapping("/admin/availability/{employeeId}")
public class AdminAvailabilityController {

    private final AvailabilityWebHandler handler;
    private final AvailabilityService service;
    private final EmployeeService employeeService;

    public AdminAvailabilityController(AvailabilityWebHandler handler, AvailabilityService service,
                                       EmployeeService employeeService) {
        this.handler = handler;
        this.service = service;
        this.employeeService = employeeService;
    }

    private static String base(Long employeeId) {
        return "/admin/availability/" + employeeId;
    }

    @GetMapping
    public String page(@PathVariable Long employeeId, @RequestParam(required = false) String month, Model model) {
        model.addAttribute("employee", employeeService.get(employeeId));
        handler.month(model, employeeId, AvailabilityWebHandler.parseMonth(month), true, base(employeeId));
        return "admin/availability";
    }

    @GetMapping("/day/{date}/sheet")
    public String sheet(@PathVariable Long employeeId,
                        @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                        @RequestParam(required = false) String month, Model model) {
        return handler.sheet(model, employeeId, date, true, base(employeeId), month);
    }

    @PostMapping("/day/{date}")
    public String add(@PathVariable Long employeeId,
                      @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                      @RequestParam(required = false) @DateTimeFormat(pattern = "HH:mm") LocalTime start,
                      @RequestParam(required = false) @DateTimeFormat(pattern = "HH:mm") LocalTime end,
                      @RequestParam(defaultValue = "false") boolean preferred,
                      @RequestParam(defaultValue = "false") boolean repeat,
                      @RequestParam(required = false) String month,
                      @AuthenticationPrincipal CurrentUser user, Model model,
                      HttpServletRequest request, HttpServletResponse response) {
        return handler.addRange(model, request, response, Actor.manager(user.id()), employeeId, date, start, end,
                preferred, repeat, base(employeeId), month);
    }

    @PostMapping("/day/{date}/all-day")
    public String allDay(@PathVariable Long employeeId,
                         @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                         @RequestParam(defaultValue = "false") boolean preferred,
                         @RequestParam(required = false) String month,
                         @AuthenticationPrincipal CurrentUser user, Model model, HttpServletRequest request) {
        return handler.act(model, request, employeeId, date, true, base(employeeId), month,
                () -> service.setAllDay(Actor.manager(user.id()), employeeId, date, preferred));
    }

    @PostMapping("/day/{date}/unavailable")
    public String unavailable(@PathVariable Long employeeId,
                              @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                              @RequestParam(required = false) String month,
                              @AuthenticationPrincipal CurrentUser user, Model model, HttpServletRequest request) {
        return handler.act(model, request, employeeId, date, true, base(employeeId), month,
                () -> service.markUnavailable(Actor.manager(user.id()), employeeId, date));
    }

    @PostMapping("/slot/{id}/delete")
    public String delete(@PathVariable Long employeeId, @PathVariable Long id,
                         @RequestParam(required = false) String month,
                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                         @AuthenticationPrincipal CurrentUser user, Model model, HttpServletRequest request) {
        return handler.actOnSlot(model, request, employeeId, true, base(employeeId), month, date,
                () -> service.deleteSlot(Actor.manager(user.id()), employeeId, id));
    }



    @PostMapping("/week/{monday}/submit")
    public String submit(@PathVariable Long employeeId,
                         @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate monday,
                         @RequestParam(required = false) String note, @RequestParam(required = false) String month,
                         @AuthenticationPrincipal CurrentUser user, Model model, HttpServletRequest request) {
        return handler.act(model, request, employeeId, monday, true, base(employeeId), month,
                () -> service.submitWeek(Actor.manager(user.id()), employeeId, monday, note));
    }
}
