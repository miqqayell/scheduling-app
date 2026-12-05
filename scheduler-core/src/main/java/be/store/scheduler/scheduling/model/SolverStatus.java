package be.store.scheduler.scheduling.model;

public enum SolverStatus {
    /** Proven best schedule for the objective. */
    OPTIMAL,
    /** Valid schedule found; the time limit stopped the search before proving it is the best. */
    FEASIBLE,
    /** No schedule satisfies all hard rules. See the diagnostics. */
    INFEASIBLE,
    /** The time limit was reached before any valid schedule was found. */
    TIMEOUT,
    /** Unexpected failure (bad model, native library problem, ...). */
    ERROR
}
