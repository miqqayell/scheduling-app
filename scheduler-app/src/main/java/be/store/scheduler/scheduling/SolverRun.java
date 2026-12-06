package be.store.scheduler.scheduling;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "solver_run")
public class SolverRun {

    public static final String RUNNING = "RUNNING";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "week_id", nullable = false)
    private Long weekId;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "duration_ms")
    private Long durationMs;

    private Long objective;

    @Column(name = "started_by")
    private Long startedBy;

    @Column(name = "input_json", columnDefinition = "text")
    private String inputJson;

    @JdbcTypeCode(SqlTypes.JSON)
    private String diagnostics;

    @JdbcTypeCode(SqlTypes.JSON)
    private String gaps;

    protected SolverRun() {
    }

    public SolverRun(Long weekId, Long startedBy, Instant startedAt) {
        this.weekId = weekId;
        this.startedBy = startedBy;
        this.startedAt = startedAt;
        this.status = RUNNING;
    }

    public void finish(String status, Instant finishedAt, long durationMs, long objective, String inputJson,
                       String diagnostics, String gaps) {
        this.status = status;
        this.finishedAt = finishedAt;
        this.durationMs = durationMs;
        this.objective = objective;
        this.inputJson = inputJson;
        this.diagnostics = diagnostics;
        this.gaps = gaps;
    }

    public boolean isRunning() {
        return RUNNING.equals(status);
    }

    public boolean hasSchedule() {
        return "OPTIMAL".equals(status) || "FEASIBLE".equals(status);
    }

    public Long getId() {
        return id;
    }

    public Long getWeekId() {
        return weekId;
    }

    public String getStatus() {
        return status;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public Long getDurationMs() {
        return durationMs;
    }

    public String getInputJson() {
        return inputJson;
    }

    public String getDiagnostics() {
        return diagnostics;
    }

    public String getGaps() {
        return gaps;
    }
}
