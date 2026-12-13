package be.store.scheduler.availability;

import be.store.scheduler.employee.Role;
import be.store.scheduler.employee.Skill;
import be.store.scheduler.schedule.DayHours;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;

public final class AvailabilityViews {

    private AvailabilityViews() {
    }

    public record SlotView(Long id, LocalTime start, LocalTime end, boolean preferred, Kind kind) {

        public enum Kind { ALL_DAY, FROM, UNTIL, RANGE }

        public boolean allDay() {
            return kind == Kind.ALL_DAY;
        }
    }

    public record ShiftView(LocalDate date, LocalTime start, LocalTime end, boolean changed) {
    }

    public record DayView(LocalDate date, boolean inMonth, DayHours hours, List<SlotView> slots, ShiftView shift, boolean editable,
                          boolean past, boolean today) {

        public boolean notAvailable() {
            return slots.isEmpty();
        }
    }

    public record WeekView(LocalDate monday, int isoWeek, ZonedDateTime deadline, boolean deadlinePassed,
                           boolean editable, boolean submitted, String note, List<DayView> days) {

        public LocalDate sunday() {
            return monday.plusDays(6);
        }

        public boolean hasAnySlot() {
            return days.stream().anyMatch(d -> !d.slots().isEmpty());
        }
    }

    public record MonthView(YearMonth month, YearMonth previous, YearMonth next, boolean hasPrevious, boolean hasNext,
                            List<WeekView> weeks) {
    }

    public record MatrixRow(Long employeeId, String name, Role role, List<Skill> skills, boolean submitted, String note,
                            Map<LocalDate, List<SlotView>> slots, int availableMinutes) {
    }

    public record WeekMatrix(LocalDate monday, List<DayHours> days, List<MatrixRow> rows, List<MatrixRow> missing,
                             int submittedCount, int expectedCount, int canOpen, int canClose, Instant deadline,
                             boolean deadlinePassed) {
    }
}
