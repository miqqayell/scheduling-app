package be.store.scheduler.web;

import be.store.scheduler.availability.AvailabilityReminderService;
import be.store.scheduler.availability.AvailabilityService;
import be.store.scheduler.schedule.ScheduleWeekRepository;
import be.store.scheduler.schedule.Weeks;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import java.time.Clock;
import java.time.LocalDate;

@Controller
@RequestMapping("/admin")
public class AdminController {

    private final AvailabilityService availabilityService;
    private final ScheduleWeekRepository weeks;
    private final Clock clock;
    private final AvailabilityReminderService reminders;

    public AdminController(AvailabilityService availabilityService, ScheduleWeekRepository weeks, Clock clock,
                           AvailabilityReminderService reminders) {
        this.reminders = reminders;
        this.availabilityService = availabilityService;
        this.weeks = weeks;
        this.clock = clock;
    }

    @GetMapping
    public String overview(Model model) {
        LocalDate monday = Weeks.mondayOf(LocalDate.now(clock)).plusWeeks(1);
        var matrix = availabilityService.matrix(monday);
        model.addAttribute("monday", monday);
        model.addAttribute("isoWeek", Weeks.isoWeek(monday));
        model.addAttribute("matrix", matrix);
        model.addAttribute("deadline", matrix.deadline().atZone(Weeks.ZONE));
        model.addAttribute("week", weeks.findByWeekStart(monday).orElse(null));
        model.addAttribute("reminded", reminders.lastSent(monday).orElse(null));
        return "admin/overview";
    }

    @GetMapping("/{section:overtime}")
    public String section(@PathVariable String section, Model model) {
        model.addAttribute("section", section);
        return "admin/empty-section";
    }
}
