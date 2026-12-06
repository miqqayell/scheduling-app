package be.store.scheduler.schedule;

import be.store.scheduler.rules.StoreDayHours;
import be.store.scheduler.rules.StoreDayHoursRepository;
import be.store.scheduler.rules.StoreSettings;
import be.store.scheduler.rules.StoreSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class StoreCalendar {

    private final StoreDayHoursRepository hours;
    private final ScheduleWeekRepository weeks;
    private final StoreSettingsRepository settings;

    public StoreCalendar(StoreDayHoursRepository hours, ScheduleWeekRepository weeks, StoreSettingsRepository settings) {
        this.hours = hours;
        this.weeks = weeks;
        this.settings = settings;
    }

    @Transactional(readOnly = true)
    public Map<LocalDate, DayHours> hoursBetween(LocalDate from, LocalDate to) {
        Map<DayOfWeek, StoreDayHours> regular = new EnumMap<>(DayOfWeek.class);
        hours.findAll().forEach(h -> regular.put(h.getDay(), h));
        Map<LocalDate, ScheduleWeek> weekByMonday = new HashMap<>();
        weeks.findByWeekStartBetweenOrderByWeekStartAsc(Weeks.mondayOf(from), to)
                .forEach(w -> weekByMonday.put(w.getWeekStart(), w));

        Map<LocalDate, DayHours> result = new java.util.TreeMap<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            LocalDate date = d;
            Optional<WeekDayOverride> override = Optional.ofNullable(weekByMonday.get(Weeks.mondayOf(date)))
                    .flatMap(w -> w.overrideFor(date));
            if (override.isPresent()) {
                WeekDayOverride o = override.get();
                result.put(date, new DayHours(date, o.getOpensAt(), o.getClosesAt(), true, o.getNote()));
            } else {
                StoreDayHours h = regular.get(date.getDayOfWeek());
                result.put(date, new DayHours(date, h.getOpensAt(), h.getClosesAt(), false, null));
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public DayHours hoursOn(LocalDate date) {
        return hoursBetween(date, date).get(date);
    }

    @Transactional(readOnly = true)
    public Instant deadlineFor(LocalDate monday) {
        return weeks.findByWeekStart(monday)
                .map(ScheduleWeek::getAvailabilityDeadline)
                .orElseGet(() -> {
                    StoreSettings s = settings.current();
                    return Weeks.deadline(monday, s.getAvailabilityDeadlineDay(), s.getAvailabilityDeadlineTime());
                });
    }
}
