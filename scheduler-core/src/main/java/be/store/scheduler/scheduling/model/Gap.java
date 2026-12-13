package be.store.scheduler.scheduling.model;

import java.time.LocalDate;
import java.time.LocalTime;

public record Gap(LocalDate date, LocalTime start, LocalTime end, Kind kind, int needed, int planned, String skill) {

    public enum Kind { NOT_ENOUGH_PEOPLE, NO_OPENER, NO_CLOSER, MISSING_SKILL }
}
