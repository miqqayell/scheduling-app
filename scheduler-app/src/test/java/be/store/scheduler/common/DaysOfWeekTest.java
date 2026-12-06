package be.store.scheduler.common;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.util.EnumSet;
import java.util.Locale;

import static java.time.DayOfWeek.FRIDAY;
import static java.time.DayOfWeek.MONDAY;
import static java.time.DayOfWeek.SATURDAY;
import static java.time.DayOfWeek.SUNDAY;
import static java.time.DayOfWeek.THURSDAY;
import static java.time.DayOfWeek.TUESDAY;
import static java.time.DayOfWeek.WEDNESDAY;
import static org.assertj.core.api.Assertions.assertThat;

class DaysOfWeekTest {

    @Test
    void maskRoundTrips() {
        for (int mask = 1; mask <= 127; mask++) {
            assertThat(DaysOfWeek.toMask(DaysOfWeek.fromMask(mask))).isEqualTo(mask);
        }
        assertThat(DaysOfWeek.toMask(EnumSet.of(MONDAY))).isEqualTo(1);
        assertThat(DaysOfWeek.toMask(EnumSet.of(SUNDAY))).isEqualTo(64);
    }

    @Test
    void labelsAreShortAndReadable() {
        assertThat(DaysOfWeek.label(EnumSet.allOf(DayOfWeek.class), Locale.ENGLISH)).isNull();
        assertThat(DaysOfWeek.label(EnumSet.range(MONDAY, FRIDAY), Locale.ENGLISH)).isEqualTo("Mon–Fri");
        assertThat(DaysOfWeek.label(EnumSet.of(SATURDAY, SUNDAY), Locale.ENGLISH)).isEqualTo("Sat, Sun");
        assertThat(DaysOfWeek.label(EnumSet.of(MONDAY, WEDNESDAY, FRIDAY), Locale.ENGLISH)).isEqualTo("Mon, Wed, Fri");
        assertThat(DaysOfWeek.label(EnumSet.of(MONDAY, TUESDAY, THURSDAY, FRIDAY, SATURDAY), Locale.ENGLISH))
                .isEqualTo("Mon, Tue, Thu–Sat");
    }
}
