package be.store.scheduler.scheduling.time;

import be.store.scheduler.scheduling.model.ShiftData;

import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;

/** Human-readable labels used in diagnostic messages, e.g. "Thursday Closing (17:00–22:00)". */
public final class Labels {

    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private Labels() {
    }

    public static String shift(ShiftData shift) {
        return dayName(shift) + " " + shift.name() + " (" + shift.start().format(HH_MM) + "–" + shift.end().format(HH_MM) + ")";
    }

    public static String dayName(ShiftData shift) {
        return shift.date().getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
    }

    public static String hours(int minutes) {
        if (minutes % 60 == 0) {
            return (minutes / 60) + " h";
        }
        return String.format(Locale.ROOT, "%.1f h", minutes / 60.0);
    }
}
