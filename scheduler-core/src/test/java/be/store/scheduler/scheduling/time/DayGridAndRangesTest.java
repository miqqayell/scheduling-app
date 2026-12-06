package be.store.scheduler.scheduling.time;

import be.store.scheduler.scheduling.model.DayPlan;
import be.store.scheduler.scheduling.model.EmployeeData;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static be.store.scheduler.scheduling.TestData.day;
import static be.store.scheduler.scheduling.TestData.person;
import static be.store.scheduler.scheduling.TestData.slot;
import static be.store.scheduler.scheduling.TestData.t;
import static org.assertj.core.api.Assertions.assertThat;

class DayGridAndRangesTest {

    @Test
    void gridSplitsTheDayIntoBlocksWithTheirNeeds() {
        DayPlan day = new DayPlan(day(0, "05:30", "21:00", 1).date(), t("05:30"), t("21:00"),
                List.of(new DayPlan.CoverageNeed(t("05:30"), t("21:00"), 1), new DayPlan.CoverageNeed(t("11:00"), t("15:00"), 2)),
                null, null);
        DayGrid grid = new DayGrid(day, 30);

        assertThat(grid.size()).isEqualTo(31);
        assertThat(grid.first().start()).isEqualTo(t("05:30"));
        assertThat(grid.last().end()).isEqualTo(t("21:00"));
        assertThat(grid.slots().stream().filter(s -> s.needed() == 2).count()).isEqualTo(8);
        assertThat(grid.neededMinutes()).isEqualTo(930 + 240);
    }

    @Test
    void lastBlockIsShorterWhenHoursDoNotFitTheGrid() {
        DayGrid grid = new DayGrid(day(0, "05:30", "21:00", 1), 60);

        assertThat(grid.last().start()).isEqualTo(t("20:30"));
        assertThat(grid.last().minutes()).isEqualTo(30);
    }

    @Test
    void touchingAvailabilityIsMergedAndShortWindowsAreNotUsable() {
        EmployeeData e = person("a", Set.of(), List.of(slot(0, "05:30", "08:00"), slot(0, "08:00", "10:00"),
                slot(0, "15:00", "17:00"), slot(0, "19:00", "23:00")));

        List<Ranges.Range> usable = Ranges.usable(e, day(0, "05:30", "21:00", 1), 180);

        assertThat(usable).containsExactly(new Ranges.Range(t("05:30"), t("10:00")));
        assertThat(Ranges.availableFor(e, day(0, "05:30", "21:00", 1).date(), t("07:00"), t("09:00"))).isTrue();
    }
}
