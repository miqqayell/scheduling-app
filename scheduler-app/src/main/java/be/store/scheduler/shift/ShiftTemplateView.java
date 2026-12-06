package be.store.scheduler.shift;

import java.time.LocalTime;
import java.util.List;

public record ShiftTemplateView(
        Long id,
        String name,
        String daysLabel,
        LocalTime startTime,
        LocalTime endTime,
        boolean crossesMidnight,
        int durationMinutes,
        int minStaff,
        int maxStaff,
        List<Requirement> requirements) {

    public boolean everyDay() {
        return daysLabel == null;
    }

    public record Requirement(String skillCode, String skillLabel, String shortLabel, String letter, int count) {
    }
}
