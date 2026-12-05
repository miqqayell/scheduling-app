package be.store.scheduler.scheduling.model;

import java.util.List;

/**
 * Output of a solver run.
 *
 * @param assignments empty when no schedule was found
 * @param diagnostics plain-language messages for the manager (pre-check failures, warnings)
 */
public record ScheduleResult(
        SolverStatus status,
        List<Assignment> assignments,
        long objectiveValue,
        long durationMs,
        List<Diagnostic> diagnostics) {

    public ScheduleResult {
        assignments = assignments == null ? List.of() : List.copyOf(assignments);
        diagnostics = diagnostics == null ? List.of() : List.copyOf(diagnostics);
    }

    public boolean hasSchedule() {
        return status == SolverStatus.OPTIMAL || status == SolverStatus.FEASIBLE;
    }

    public record Assignment(String employeeId, String shiftId) {
    }
}
