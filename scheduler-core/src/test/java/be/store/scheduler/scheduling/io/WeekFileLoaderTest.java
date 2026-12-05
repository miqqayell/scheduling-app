package be.store.scheduler.scheduling.io;

import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.ShiftData;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WeekFileLoaderTest {

    private final WeekFileLoader loader = new WeekFileLoader();

    @Test
    void loadsSampleWeekAndExpandsTemplates() throws Exception {
        SchedulingInput input = loader.load(Path.of("sample-data/week-51.json"));

        assertThat(input.shifts()).hasSize(21);
        ShiftData thursdayClosing = input.shiftsById().get("THU-Closing");
        assertThat(thursdayClosing.start()).isEqualTo(LocalDateTime.of(2026, 12, 17, 17, 0));
        assertThat(thursdayClosing.requirements()).extracting(r -> r.skill()).containsExactly("CLOSE", "CASH_COUNT", "BAKERY");
        assertThat(input.settings().defaultMaxMinutesPerWeek()).isEqualTo(20 * 60);

        EmployeeData mikayel = input.employeesById().get("mikayel");
        assertThat(mikayel.coreStaff()).isTrue();
        assertThat(mikayel.availability()).anyMatch(s -> s.preferred() && s.start().getDayOfMonth() == 15);
        assertThat(input.employeesById().get("ruben").active()).isFalse();
        assertThat(input.employeesById().get("sofie").submitted()).isFalse();
    }

    @Test
    void rangesEndingAfterMidnightGoToTheNextDay() throws Exception {
        String json = """
                {"weekStart":"2026-12-14",
                 "shiftTemplates":[{"name":"Night","days":["FRI"],"start":"22:00","end":"02:00","minStaff":1,"maxStaff":1}],
                 "employees":[{"id":"x","availability":{"FRI":["20:00-03:00"]}}]}
                """;
        SchedulingInput input = loader.load(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));

        ShiftData night = input.shifts().getFirst();
        assertThat(night.id()).isEqualTo("FRI-Night");
        assertThat(night.end()).isEqualTo(LocalDateTime.of(2026, 12, 19, 2, 0));
        assertThat(input.employees().getFirst().availability().getFirst().end()).isEqualTo(LocalDateTime.of(2026, 12, 19, 3, 0));
    }

    @Test
    void rejectsWeekNotStartingOnMondayAndUnknownLocks() {
        String notMonday = """
                {"weekStart":"2026-12-15","shiftTemplates":[],"employees":[]}""";
        assertThatThrownBy(() -> loader.load(new ByteArrayInputStream(notMonday.getBytes(StandardCharsets.UTF_8))))
                .hasMessageContaining("Monday");

        String badLock = """
                {"weekStart":"2026-12-14","shiftTemplates":[],"employees":[{"id":"a"}],
                 "locked":[{"employee":"a","shift":"THU-Closing"}]}""";
        assertThatThrownBy(() -> loader.load(new ByteArrayInputStream(badLock.getBytes(StandardCharsets.UTF_8))))
                .hasMessageContaining("unknown shift");
    }
}
