package be.store.scheduler.rules;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public class StoreHoursForm {

    private List<Day> days = new ArrayList<>();

    public static StoreHoursForm of(List<StoreDayHours> hours) {
        StoreHoursForm form = new StoreHoursForm();
        hours.forEach(h -> {
            Day day = new Day();
            day.setDay(h.getDay());
            day.setOpensAt(h.getOpensAt());
            day.setClosesAt(h.getClosesAt());
            form.days.add(day);
        });
        return form;
    }

    public List<Day> getDays() {
        return days;
    }

    public void setDays(List<Day> days) {
        this.days = days == null ? new ArrayList<>() : days;
    }

    public static class Day {

        private DayOfWeek day;

        @DateTimeFormat(pattern = "HH:mm")
        private LocalTime opensAt;

        @DateTimeFormat(pattern = "HH:mm")
        private LocalTime closesAt;

        public DayOfWeek getDay() {
            return day;
        }

        public void setDay(DayOfWeek day) {
            this.day = day;
        }

        public LocalTime getOpensAt() {
            return opensAt;
        }

        public void setOpensAt(LocalTime opensAt) {
            this.opensAt = opensAt;
        }

        public LocalTime getClosesAt() {
            return closesAt;
        }

        public void setClosesAt(LocalTime closesAt) {
            this.closesAt = closesAt;
        }
    }
}
