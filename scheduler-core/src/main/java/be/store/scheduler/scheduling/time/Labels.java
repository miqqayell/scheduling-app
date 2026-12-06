package be.store.scheduler.scheduling.time;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;

public final class Labels {

    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private Labels() {
    }

    public static String day(LocalDate date) {
        return date.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + date.getDayOfMonth();
    }

    public static String time(LocalTime time) {
        return time.format(HH_MM);
    }

    public static String range(LocalTime start, LocalTime end) {
        return time(start) + "–" + time(end);
    }

    public static String hours(int minutes) {
        if (minutes % 60 == 0) {
            return (minutes / 60) + " h";
        }
        return String.format(Locale.ROOT, "%.1f h", minutes / 60.0);
    }

    public static String people(int n) {
        return n == 1 ? "1 person" : n + " people";
    }
}
