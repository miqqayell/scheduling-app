package be.store.scheduler.scheduling.model;

public record Settings(
        int slotMinutes,
        int minShiftMinutes,
        int maxShiftMinutes,
        int usualMinShiftMinutes,
        int usualMaxShiftMinutes,
        int defaultMaxMinutesPerWeek,
        int maxMinutesPerDay,
        int minRestMinutes,
        int maxConsecutiveDays,
        int solverTimeLimitSeconds,
        int numSearchWorkers,
        Weights weights) {

    public Settings {
        if (slotMinutes <= 0 || 60 % slotMinutes != 0) {
            throw new IllegalArgumentException("slotMinutes must divide 60");
        }
        if (minShiftMinutes > maxShiftMinutes) {
            throw new IllegalArgumentException("minShiftMinutes must not exceed maxShiftMinutes");
        }
        if (usualMinShiftMinutes > usualMaxShiftMinutes) {
            throw new IllegalArgumentException("usualMinShiftMinutes must not exceed usualMaxShiftMinutes");
        }
        weights = weights == null ? Weights.defaults() : weights;
    }

    public static Settings defaults() {
        return new Settings(30, 3 * 60, 510, 5 * 60, 7 * 60, 20 * 60, 9 * 60, 11 * 60, 5, 10, 0, Weights.defaults());
    }

    public Settings withTimeLimitSeconds(int seconds) {
        return new Settings(slotMinutes, minShiftMinutes, maxShiftMinutes, usualMinShiftMinutes,
                usualMaxShiftMinutes, defaultMaxMinutesPerWeek, maxMinutesPerDay,
                minRestMinutes, maxConsecutiveDays, seconds, numSearchWorkers, weights);
    }

    public Settings withWeights(Weights newWeights) {
        return new Settings(slotMinutes, minShiftMinutes, maxShiftMinutes, usualMinShiftMinutes,
                usualMaxShiftMinutes, defaultMaxMinutesPerWeek, maxMinutesPerDay,
                minRestMinutes, maxConsecutiveDays, solverTimeLimitSeconds, numSearchWorkers, newWeights);
    }

    public record Weights(int uncovered, int overstaffed, int shortShift, int longShift, int minHoursShortfall,
                          int fairnessDeviation, int preferredSlot) {

        public static Weights defaults() {
            return new Weights(100, 2, 8, 2, 10, 2, 1);
        }
    }
}
