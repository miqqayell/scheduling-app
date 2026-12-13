package be.store.scheduler.scheduling.io;

import be.store.scheduler.scheduling.model.AvailabilitySlot;
import be.store.scheduler.scheduling.model.DayOff;
import be.store.scheduler.scheduling.model.DayPlan;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.Shift;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WeekFilesTest {

    private final WeekFiles files = new WeekFiles();

    @Test
    void loadsSampleWeekWithFromUntilAndAllDayTokens() throws Exception {
        SchedulingInput input = files.load(Path.of("sample-data/week-51.json"));

        assertThat(input.days()).hasSize(7);
        DayPlan saturday = input.days().get(5);
        assertThat(saturday.opensAt()).isEqualTo(LocalTime.of(6, 30));
        assertThat(saturday.neededAt(LocalTime.of(12, 0), LocalTime.of(12, 30))).isEqualTo(2);

        EmployeeData nina = input.employeesById().get("nina");
        AvailabilitySlot monday = nina.availability().getFirst();
        assertThat(monday.start()).isEqualTo(LocalTime.of(15, 0));
        assertThat(monday.end()).isEqualTo(LocalTime.of(21, 0));

        EmployeeData lena = input.employeesById().get("lena");
        assertThat(lena.availability()).anySatisfy(a -> {
            assertThat(a.start()).isEqualTo(LocalTime.of(6, 30));
            assertThat(a.end()).isEqualTo(LocalTime.of(21, 0));
        });
        assertThat(input.skillName("OPEN")).isEqualTo("Open the store");
    }

    @Test
    void writingAndReadingGivesTheSameInput() throws Exception {
        SchedulingInput original = files.load(Path.of("sample-data/week-51.json"));
        LocalDate tuesday = original.days().get(1).date();
        original = original
                .withLocked(List.of(new Shift("nina", tuesday, LocalTime.of(15, 0), LocalTime.of(21, 0))))
                .withDaysOff(List.of(new DayOff("lena", tuesday)));
        String json = files.write(original, "round trip");
        SchedulingInput again = files.load(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));

        assertThat(again.days()).isEqualTo(original.days());
        assertThat(again.employees()).isEqualTo(original.employees());
        assertThat(again.settings()).isEqualTo(original.settings());
        assertThat(again.locked()).isEqualTo(original.locked());
        assertThat(again.daysOff()).isEqualTo(original.daysOff());
    }

    @Test
    void rejectsBadInput() {
        String bad = """
                {"weekStart":"2026-12-15","days":{}}""";
        assertThatThrownBy(() -> files.load(new ByteArrayInputStream(bad.getBytes(StandardCharsets.UTF_8))))
                .hasMessageContaining("Monday");
        String badRange = """
                {"weekStart":"2026-12-14","days":{"MON":{"hours":"21:00-05:30"}}}""";
        assertThatThrownBy(() -> files.load(new ByteArrayInputStream(badRange.getBytes(StandardCharsets.UTF_8))))
                .hasMessageContaining("not a valid time range");
    }
}
