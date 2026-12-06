package be.store.scheduler.schedule;

import be.store.scheduler.SchedulerApplication;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;

public final class Weeks {

    public static final ZoneId ZONE = ZoneId.of(SchedulerApplication.TIME_ZONE);

    private Weeks() {
    }

    public static LocalDate mondayOf(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    public static int isoWeek(LocalDate date) {
        return date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
    }

    public static Instant deadline(LocalDate monday, DayOfWeek deadlineDay, LocalTime deadlineTime) {
        LocalDate day = monday.minusWeeks(1).with(TemporalAdjusters.nextOrSame(deadlineDay));
        return day.atTime(deadlineTime).atZone(ZONE).toInstant();
    }
}
