package be.store.scheduler.scheduling.time;

import be.store.scheduler.scheduling.model.ShiftData;
import org.junit.jupiter.api.Test;

import java.util.List;

import static be.store.scheduler.scheduling.TestData.at;
import static be.store.scheduler.scheduling.TestData.preferred;
import static be.store.scheduler.scheduling.TestData.shift;
import static be.store.scheduler.scheduling.TestData.slot;
import static org.assertj.core.api.Assertions.assertThat;

class TimeRangesTest {

    private final ShiftData closing = shift("THU-Closing", 3, "17:00", "22:00", 2, 3);

    @Test
    void slotCoveringTheWholeShiftCounts() {
        assertThat(TimeRanges.covers(List.of(slot(3, "17:00", "22:00")), closing)).isTrue();
        assertThat(TimeRanges.covers(List.of(slot(3, "07:00", "22:00")), closing)).isTrue();
    }

    @Test
    void slotCoveringOnlyPartOfTheShiftDoesNotCount() {
        assertThat(TimeRanges.covers(List.of(slot(3, "17:00", "20:00")), closing)).isFalse();
        assertThat(TimeRanges.covers(List.of(slot(3, "17:30", "22:00")), closing)).isFalse();
        assertThat(TimeRanges.covers(List.of(slot(2, "17:00", "22:00")), closing)).as("other day").isFalse();
    }

    @Test
    void touchingSlotsAreMergedButGapsAreNot() {
        ShiftData afternoonToEvening = shift("THU-Long", 3, "15:00", "20:00", 1, 1);
        assertThat(TimeRanges.covers(List.of(slot(3, "13:00", "17:00"), slot(3, "17:00", "22:00")), afternoonToEvening)).isTrue();
        assertThat(TimeRanges.covers(List.of(slot(3, "13:00", "17:00"), slot(3, "17:15", "22:00")), afternoonToEvening)).isFalse();
    }

    @Test
    void shiftCrossingMidnightNeedsAvailabilityCrossingMidnight() {
        ShiftData night = shift("FRI-Night", 4, "22:00", "02:00", 1, 1);
        assertThat(night.end()).isEqualTo(at(5, "02:00"));
        assertThat(night.durationMinutes()).isEqualTo(240);
        assertThat(TimeRanges.covers(List.of(slot(4, "18:00", "23:59")), night)).isFalse();
        assertThat(TimeRanges.covers(List.of(slot(4, "18:00", "23:59"),
                new be.store.scheduler.scheduling.model.AvailabilitySlot(at(4, "23:59"), at(5, "03:00"), false)), night)).isTrue();
    }

    @Test
    void preferredOnlyCountsPreferredSlots() {
        assertThat(TimeRanges.coveredByPreferred(List.of(slot(3, "17:00", "22:00")), closing)).isFalse();
        assertThat(TimeRanges.coveredByPreferred(List.of(preferred(3, "17:00", "22:00")), closing)).isTrue();
    }

    @Test
    void backToBackShiftsDoNotOverlap() {
        ShiftData afternoon = shift("THU-Afternoon", 3, "13:00", "17:00", 1, 1);
        ShiftData longDay = shift("THU-Long", 3, "12:00", "18:00", 1, 1);
        assertThat(TimeRanges.overlap(afternoon, closing)).isFalse();
        assertThat(TimeRanges.overlap(longDay, closing)).isTrue();
    }

    @Test
    void restRuleOnlyAppliesBetweenDays() {
        ShiftData afternoon = shift("THU-Afternoon", 3, "13:00", "17:00", 1, 1);
        ShiftData fridayMorning = shift("FRI-Morning", 4, "07:00", "13:00", 1, 1);
        ShiftData fridayAfternoon = shift("FRI-Afternoon", 4, "13:00", "17:00", 1, 1);
        assertThat(TimeRanges.violatesRest(afternoon, closing, 11 * 60)).as("same day").isFalse();
        assertThat(TimeRanges.violatesRest(closing, fridayMorning, 11 * 60)).as("22:00 → 07:00 is 9 h").isTrue();
        assertThat(TimeRanges.violatesRest(fridayMorning, closing, 11 * 60)).as("order does not matter").isTrue();
        assertThat(TimeRanges.violatesRest(closing, fridayAfternoon, 11 * 60)).as("22:00 → 13:00 is 15 h").isFalse();
    }
}
