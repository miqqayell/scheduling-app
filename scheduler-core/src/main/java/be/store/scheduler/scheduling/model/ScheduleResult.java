package be.store.scheduler.scheduling.model;

import java.util.List;

public record ScheduleResult(
        SolverStatus status,
        List<Shift> shifts,
        List<Gap> gaps,
        long objectiveValue,
        long durationMs,
        List<Diagnostic> diagnostics) {

    public ScheduleResult {
        shifts = shifts == null ? List.of() : List.copyOf(shifts);
        gaps = gaps == null ? List.of() : List.copyOf(gaps);
        diagnostics = diagnostics == null ? List.of() : List.copyOf(diagnostics);
    }

    public boolean hasSchedule() {
        return status == SolverStatus.OPTIMAL || status == SolverStatus.FEASIBLE;
    }

    public boolean fullyCovered() {
        return hasSchedule() && gaps.isEmpty();
    }
}
