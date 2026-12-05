package be.store.scheduler.scheduling.model;

/**
 * Store rules used by the solver. All durations are integer minutes (CP-SAT only handles integers).
 *
 * @param minRestMinutes     minimum gap between a shift and a shift on a later day
 *                           (shifts on the same day are limited by the daily limits instead)
 * @param numSearchWorkers   0 = use all available processors
 */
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

    /** Defaults that match the brief: 20 h/week, 9 h/day, 2 shifts/day, 11 h rest, 5 days in a row, 10 s. */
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

    /**
     * Weights of the soft goals. Each weight is a cost per minute (or per occurrence) in the objective,
     * which the solver minimises.
     *
     * @param minHoursShortfall  cost per minute an employee stays below their minimum hours
     * @param fairnessDeviation  cost per minute an employee is away from their fair share of the work
     * @param preferredSlot      reward per minute worked inside a slot the employee marked "preferred"
     */
    public record Weights(int minHoursShortfall, int fairnessDeviation, int preferredSlot) {

        public static Weights defaults() {
            return new Weights(10, 2, 1);
        }
    }
}
