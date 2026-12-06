package be.store.scheduler.schedule;

import java.time.LocalDate;
import java.time.LocalTime;

public record DayHours(LocalDate date, LocalTime opensAt, LocalTime closesAt, boolean changed, String note) {
}
