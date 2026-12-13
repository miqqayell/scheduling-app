package be.store.scheduler.schedule;

import be.store.scheduler.scheduling.time.Ranges.Range;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class KeepLengthTest {

    private static Range range(String start, String end) {
        return new Range(LocalTime.parse(start), LocalTime.parse(end));
    }

    @Test
    void aMovedShiftKeepsItsLengthAndStaysCloseToItsOldTime() {
        assertThat(DayEditViewService.keepLength(List.of(range("13:00", "21:00")), LocalTime.of(11, 0), 300))
                .contains(range("13:00", "18:00"));
        assertThat(DayEditViewService.keepLength(List.of(range("05:30", "14:00")), LocalTime.of(16, 0), 300))
                .contains(range("09:00", "14:00"));
        assertThat(DayEditViewService.keepLength(List.of(range("05:30", "11:00"), range("15:00", "21:00")), LocalTime.of(16, 0), 300))
                .contains(range("16:00", "21:00"));
        assertThat(DayEditViewService.keepLength(List.of(range("13:00", "16:00")), LocalTime.of(11, 0), 300)).isEmpty();
    }
}
