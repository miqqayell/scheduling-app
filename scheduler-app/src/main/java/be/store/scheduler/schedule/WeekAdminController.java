package be.store.scheduler.schedule;

import be.store.scheduler.availability.AvailabilityService;
import be.store.scheduler.common.BusinessRuleException;
import be.store.scheduler.rules.SettingsService;
import be.store.scheduler.web.Flash;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/admin/weeks")
public class WeekAdminController {

    private final ScheduleWeekService weekService;
    private final ScheduleWeekRepository weeks;
    private final AvailabilityService availabilityService;
    private final StoreCalendar calendar;
    private final SettingsService settingsService;
    private final Clock clock;

    public WeekAdminController(ScheduleWeekService weekService, ScheduleWeekRepository weeks,
                               AvailabilityService availabilityService, StoreCalendar calendar,
                               SettingsService settingsService, Clock clock) {
        this.weekService = weekService;
        this.weeks = weeks;
        this.availabilityService = availabilityService;
        this.calendar = calendar;
        this.settingsService = settingsService;
        this.clock = clock;
    }

    public record WeekRow(LocalDate monday, int isoWeek, ZonedDateTime deadline, boolean deadlinePassed,
                          ScheduleWeek week, int submitted, int expected) {
    }

    @GetMapping
    public String list(Model model) {
        LocalDate first = Weeks.mondayOf(LocalDate.now(clock));
        int ahead = settingsService.current().getAvailabilityWeeksAhead();
        Map<LocalDate, ScheduleWeek> existing = new HashMap<>();
        weeks.findByWeekStartBetweenOrderByWeekStartAsc(first, first.plusWeeks(ahead))
                .forEach(w -> existing.put(w.getWeekStart(), w));
        List<WeekRow> rows = new ArrayList<>();
        for (int i = 0; i <= ahead; i++) {
            LocalDate monday = first.plusWeeks(i);
            var matrix = availabilityService.matrix(monday);
            Instant deadline = calendar.deadlineFor(monday);
            rows.add(new WeekRow(monday, Weeks.isoWeek(monday), deadline.atZone(Weeks.ZONE),
                    !Instant.now(clock).isBefore(deadline), existing.get(monday), matrix.submittedCount(),
                    matrix.expectedCount()));
        }
        model.addAttribute("rows", rows);
        return "admin/weeks";
    }

    @PostMapping
    public String create(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate monday,
                         RedirectAttributes redirect) {
        try {
            ScheduleWeek week = weekService.create(monday);
            Flash.success(redirect, "week.flash.created", week.isoWeek());
            return "redirect:/admin/weeks/" + week.getId();
        } catch (BusinessRuleException e) {
            Flash.error(redirect, e.messageKey());
            return "redirect:/admin/weeks";
        }
    }

    @GetMapping("/{id}")
    public String show(@PathVariable Long id, Model model) {
        ScheduleWeek week = weekService.get(id);
        model.addAttribute("week", week);
        model.addAttribute("matrix", availabilityService.matrix(week.getWeekStart()));
        model.addAttribute("deadline", week.getAvailabilityDeadline().atZone(Weeks.ZONE));
        model.addAttribute("deadlinePassed", week.isDeadlinePassed(Instant.now(clock)));
        return "admin/week";
    }

    @PostMapping("/{id}/days/{date}")
    public String changeDay(@PathVariable Long id, @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                            @RequestParam(required = false) @DateTimeFormat(pattern = "HH:mm") LocalTime opensAt,
                            @RequestParam(required = false) @DateTimeFormat(pattern = "HH:mm") LocalTime closesAt,
                            @RequestParam(required = false) String note, RedirectAttributes redirect) {
        try {
            weekService.changeDayHours(id, date, opensAt, closesAt, note);
            Flash.success(redirect, "week.flash.dayChanged", "");
        } catch (BusinessRuleException e) {
            Flash.error(redirect, e.messageKey());
        }
        return "redirect:/admin/weeks/" + id;
    }

    @PostMapping("/{id}/days/{date}/reset")
    public String resetDay(@PathVariable Long id, @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                           RedirectAttributes redirect) {
        weekService.resetDayHours(id, date);
        Flash.success(redirect, "week.flash.dayReset", "");
        return "redirect:/admin/weeks/" + id;
    }
}
