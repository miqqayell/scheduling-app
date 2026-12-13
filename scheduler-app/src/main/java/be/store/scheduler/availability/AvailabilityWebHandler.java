package be.store.scheduler.availability;

import be.store.scheduler.availability.AvailabilityService.Actor;
import be.store.scheduler.availability.AvailabilityService.AddResult;
import be.store.scheduler.common.BusinessRuleException;
import be.store.scheduler.schedule.StoreCalendar;
import be.store.scheduler.schedule.Weeks;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.function.Supplier;

@Component
public class AvailabilityWebHandler {

    static final String CALENDAR_FRAGMENT = "availability/month :: calendarResponse";
    static final String SHEET_FRAGMENT = "availability/sheet :: sheet";

    private final AvailabilityService service;
    private final StoreCalendar calendar;

    public AvailabilityWebHandler(AvailabilityService service, StoreCalendar calendar) {
        this.service = service;
        this.calendar = calendar;
    }

    public void month(Model model, Long employeeId, YearMonth month, boolean manager, String base) {
        YearMonth shown = month == null ? service.defaultMonth(employeeId) : month;
        model.addAttribute("view", service.month(employeeId, shown, manager));
        model.addAttribute("openWeek", manager ? null : service.nextOpenWeek(employeeId).orElse(null));
        model.addAttribute("nextShift", manager ? null : service.nextShift(employeeId).orElse(null));
        model.addAttribute("ownCalendar", !manager);
        model.addAttribute("base", base);
        model.addAttribute("monthParam", shown.toString());
    }

    public String sheet(Model model, Long employeeId, LocalDate date, boolean manager, String base, String month) {
        model.addAttribute("date", date);
        model.addAttribute("dayHours", calendar.hoursOn(date));
        model.addAttribute("day", service.week(employeeId, Weeks.mondayOf(date), manager).days().stream()
                .filter(d -> d.date().equals(date)).findFirst().orElseThrow());
        model.addAttribute("base", base);
        model.addAttribute("monthParam", month);
        return SHEET_FRAGMENT;
    }

    public String addRange(Model model, HttpServletRequest request, HttpServletResponse response, Actor actor,
                           Long employeeId, LocalDate date, LocalTime start, LocalTime end, boolean preferred,
                           boolean repeat, String base, String month) {
        try {
            AddResult result = service.addRange(actor, employeeId, date, start, end, preferred, repeat);
            if (repeat) {
                model.addAttribute("notice", "availability.repeated");
                model.addAttribute("noticeArg", result.repeatedDays());
            }
        } catch (BusinessRuleException e) {
            model.addAttribute("error", e.messageKey());
            model.addAttribute("start", start);
            model.addAttribute("end", end);
            model.addAttribute("preferred", preferred);
            model.addAttribute("repeat", repeat);
            response.setHeader("HX-Retarget", "#sheet");
            response.setHeader("HX-Reswap", "innerHTML");
            return sheet(model, employeeId, date, actor.manager(), base, month);
        }
        return afterChange(model, request, employeeId, date, actor.manager(), base, month);
    }

    public String act(Model model, HttpServletRequest request, Long employeeId, LocalDate date, boolean manager,
                      String base, String month, Runnable action) {
        try {
            action.run();
        } catch (BusinessRuleException e) {
            model.addAttribute("calendarError", e.messageKey());
        }
        return afterChange(model, request, employeeId, date, manager, base, month);
    }

    public String actOnSlot(Model model, HttpServletRequest request, Long employeeId, boolean manager, String base,
                            String month, LocalDate fallbackDate, Supplier<LocalDate> action) {
        LocalDate date = fallbackDate;
        try {
            date = action.get();
        } catch (BusinessRuleException e) {
            model.addAttribute("calendarError", e.messageKey());
        }
        return afterChange(model, request, employeeId, date, manager, base, month);
    }

    private String afterChange(Model model, HttpServletRequest request, Long employeeId, LocalDate date, boolean manager,
                               String base, String month) {
        YearMonth shown = parseMonth(month);
        if (shown == null) {
            shown = YearMonth.from(date);
        }
        if (request.getHeader("HX-Request") == null) {
            return "redirect:" + base + "?month=" + shown;
        }
        month(model, employeeId, shown, manager, base);
        return CALENDAR_FRAGMENT;
    }

    static YearMonth parseMonth(String month) {
        try {
            return month == null || month.isBlank() ? null : YearMonth.parse(month);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
