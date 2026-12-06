package be.store.scheduler.common;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.time.DayOfWeek;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class DaysOfWeek {

    private DaysOfWeek() {
    }

    public static int toMask(Collection<DayOfWeek> days) {
        int mask = 0;
        for (DayOfWeek day : days) {
            mask |= 1 << (day.getValue() - 1);
        }
        return mask;
    }

    public static EnumSet<DayOfWeek> fromMask(int mask) {
        EnumSet<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        for (DayOfWeek day : DayOfWeek.values()) {
            if ((mask & (1 << (day.getValue() - 1))) != 0) {
                days.add(day);
            }
        }
        return days;
    }

    public static String label(Set<DayOfWeek> days, Locale locale) {
        if (days.size() == 7) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        DayOfWeek[] all = DayOfWeek.values();
        int i = 0;
        while (i < all.length) {
            if (!days.contains(all[i])) {
                i++;
                continue;
            }
            int start = i;
            while (i + 1 < all.length && days.contains(all[i + 1])) {
                i++;
            }
            String first = all[start].getDisplayName(TextStyle.SHORT, locale);
            if (i - start >= 2) {
                parts.add(first + "–" + all[i].getDisplayName(TextStyle.SHORT, locale));
            } else {
                parts.add(first);
                if (i > start) {
                    parts.add(all[i].getDisplayName(TextStyle.SHORT, locale));
                }
            }
            i++;
        }
        return String.join(", ", parts);
    }

    @Converter
    public static class MaskConverter implements AttributeConverter<Set<DayOfWeek>, Integer> {

        @Override
        public Integer convertToDatabaseColumn(Set<DayOfWeek> days) {
            return days == null ? 0 : toMask(days);
        }

        @Override
        public Set<DayOfWeek> convertToEntityAttribute(Integer mask) {
            return mask == null ? EnumSet.noneOf(DayOfWeek.class) : fromMask(mask);
        }
    }
}
