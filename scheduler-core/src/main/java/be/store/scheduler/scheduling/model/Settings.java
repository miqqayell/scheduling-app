package be.store.scheduler.scheduling.model;

public record Settings(
        int defaultMaxMinutesPerWeek,
        int maxMinutesPerDay,
        int maxShiftsPerDay,
        int minRestMinutes,
        int maxConsecutiveDays,
        int solverTimeLimitSeconds,
        int numSearchWorkers,
        Weights weights) {
    public Settings {
        weights = weights == null ? Weights.defaults() : weights;
    }

    public static Settings defaults() {
        return new Settings(20 * 60, 9 * 60, 2, 11 * 60, 5, 10, 0, Weights.defaults());
    }

    public Settings withWeights(Weights newWeights) {
        return new Settings(defaultMaxMinutesPerWeek, maxMinutesPerDay, maxShiftsPerDay, minRestMinutes,
                maxConsecutiveDays, solverTimeLimitSeconds, numSearchWorkers, newWeights);
    }

    public Settings withTimeLimitSeconds(int seconds) {
        return new Settings(defaultMaxMinutesPerWeek, maxMinutesPerDay, maxShiftsPerDay, minRestMinutes,
                maxConsecutiveDays, seconds, numSearchWorkers, weights);
    }

    public record Weights(int minHoursShortfall, int fairnessDeviation, int preferredSlot) {
        public static Weights defaults() {
            return new Weights(10, 2, 1);
        }
    }
}
