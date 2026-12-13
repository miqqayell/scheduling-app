package be.store.scheduler.scheduling.model;

import java.time.LocalDate;

public record DayOff(String employeeId, LocalDate date) {
}
