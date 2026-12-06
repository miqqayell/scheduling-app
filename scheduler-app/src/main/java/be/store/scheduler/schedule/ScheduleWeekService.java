package be.store.scheduler.schedule;

import be.store.scheduler.audit.AuditAction;
import be.store.scheduler.audit.AuditService;
import be.store.scheduler.audit.AuditService.Target;
import be.store.scheduler.common.BusinessRuleException;
import be.store.scheduler.common.NotFoundException;
import be.store.scheduler.rules.StoreSettings;
import be.store.scheduler.rules.StoreSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;

@Service
public class ScheduleWeekService {

    private final ScheduleWeekRepository weeks;
    private final StoreSettingsRepository settings;
    private final StoreCalendar calendar;
    private final AuditService audit;
    private final Clock clock;

    public ScheduleWeekService(ScheduleWeekRepository weeks, StoreSettingsRepository settings, StoreCalendar calendar,
                               AuditService audit, Clock clock) {
        this.weeks = weeks;
        this.settings = settings;
        this.calendar = calendar;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public ScheduleWeek create(LocalDate monday) {
        if (monday.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new IllegalArgumentException("Week must start on a Monday");
        }
        if (monday.isBefore(Weeks.mondayOf(LocalDate.now(clock)))) {
            throw new BusinessRuleException("week.error.past");
        }
        if (weeks.findByWeekStart(monday).isPresent()) {
            throw new BusinessRuleException("week.error.exists");
        }
        StoreSettings s = settings.current();
        Instant deadline = Weeks.deadline(monday, s.getAvailabilityDeadlineDay(), s.getAvailabilityDeadlineTime());
        ScheduleWeek week = weeks.save(new ScheduleWeek(monday, deadline, Instant.now(clock)));
        audit.record(AuditAction.WEEK_CREATED, target(week), null, Map.of("deadline", deadline.toString()));
        return week;
    }

    @Transactional(readOnly = true)
    public ScheduleWeek get(Long id) {
        return weeks.findWithOverridesById(id).orElseThrow(() -> new NotFoundException("Week " + id + " not found"));
    }

    @Transactional
    public void changeDayHours(Long weekId, LocalDate date, LocalTime opensAt, LocalTime closesAt, String note) {
        ScheduleWeek week = get(weekId);
        if (date.isBefore(week.getWeekStart()) || date.isAfter(week.weekEnd())) {
            throw new NotFoundException("Date outside week");
        }
        if (opensAt == null || closesAt == null || !closesAt.isAfter(opensAt)) {
            throw new BusinessRuleException("validation.time.endAfterStart");
        }
        DayHours before = calendar.hoursOn(date);
        week.putOverride(new WeekDayOverride(week, date, opensAt, closesAt, note));
        weeks.save(week);
        audit.record(AuditAction.WEEK_DAY_HOURS_CHANGED, target(week),
                Map.of("date", date.toString(), "hours", before.opensAt() + "-" + before.closesAt()),
                Map.of("date", date.toString(), "hours", opensAt + "-" + closesAt, "note", note == null ? "" : note));
    }

    @Transactional
    public void resetDayHours(Long weekId, LocalDate date) {
        ScheduleWeek week = get(weekId);
        if (week.overrideFor(date).isEmpty()) {
            return;
        }
        DayHours before = calendar.hoursOn(date);
        week.removeOverride(date);
        weeks.save(week);
        audit.record(AuditAction.WEEK_DAY_HOURS_CHANGED, target(week),
                Map.of("date", date.toString(), "hours", before.opensAt() + "-" + before.closesAt()),
                Map.of("date", date.toString(), "hours", "regular"));
    }

    private static Target target(ScheduleWeek week) {
        return new Target("WEEK", String.valueOf(week.getId()), "Week " + week.isoWeek() + " (" + week.getWeekStart() + ")");
    }
}
