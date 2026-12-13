package be.store.scheduler.scheduling;

import be.store.scheduler.audit.AuditAction;
import be.store.scheduler.audit.AuditService;
import be.store.scheduler.audit.AuditService.Target;
import be.store.scheduler.common.BusinessRuleException;
import be.store.scheduler.common.NotFoundException;
import be.store.scheduler.schedule.ScheduleWeek;
import be.store.scheduler.schedule.ScheduleWeekRepository;
import be.store.scheduler.schedule.ShiftAssignment;
import be.store.scheduler.schedule.ShiftAssignmentRepository;
import be.store.scheduler.schedule.WeekStatus;
import be.store.scheduler.scheduling.cli.SchedulePrinter;
import be.store.scheduler.scheduling.io.WeekFiles;
import be.store.scheduler.scheduling.model.Diagnostic;
import be.store.scheduler.scheduling.model.Gap;
import be.store.scheduler.scheduling.model.ScheduleResult;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.Shift;
import be.store.scheduler.scheduling.solver.ScheduleGenerator;
import be.store.scheduler.scheduling.time.Labels;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class GenerationService {

    private static final Logger log = LoggerFactory.getLogger(GenerationService.class);

    private final ScheduleWeekRepository weeks;
    private final SolverRunRepository runs;
    private final ShiftAssignmentRepository assignments;
    private final SchedulingInputFactory inputFactory;
    private final ScheduleGenerator generator;
    private final AuditService audit;
    private final JsonMapper json;
    private final TaskExecutor executor;
    private final TransactionTemplate tx;
    private final Clock clock;

    public GenerationService(ScheduleWeekRepository weeks, SolverRunRepository runs, ShiftAssignmentRepository assignments,
                             SchedulingInputFactory inputFactory, ScheduleGenerator generator, AuditService audit,
                             JsonMapper json, TaskExecutor solverExecutor, PlatformTransactionManager transactionManager,
                             Clock clock) {
        this.weeks = weeks;
        this.runs = runs;
        this.assignments = assignments;
        this.inputFactory = inputFactory;
        this.generator = generator;
        this.audit = audit;
        this.json = json;
        this.executor = solverExecutor;
        this.tx = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    @Transactional
    public SolverRun start(Long weekId, Long actorId) {
        ScheduleWeek week = weeks.findForUpdate(weekId).orElseThrow(() -> new NotFoundException("Week " + weekId + " not found"));
        if (week.getStatus() == WeekStatus.PUBLISHED) {
            throw new BusinessRuleException("generate.error.published");
        }
        Optional<SolverRun> running = runs.findFirstByWeekIdAndStatus(weekId, SolverRun.RUNNING);
        if (running.isPresent()) {
            return running.get();
        }
        SolverRun run = runs.save(new SolverRun(weekId, actorId, Instant.now(clock)));
        Long runId = run.getId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                executor.execute(() -> execute(runId));
            }
        });
        return run;
    }

    public SolverRun generateNow(Long weekId, Long actorId) {
        Long runId = tx.execute(status -> {
            ScheduleWeek week = weeks.findById(weekId).orElseThrow();
            return runs.save(new SolverRun(week.getId(), actorId, Instant.now(clock))).getId();
        });
        execute(runId);
        return runs.findById(runId).orElseThrow();
    }

    @Transactional(readOnly = true)
    public Optional<SolverRun> latest(Long weekId) {
        return runs.findFirstByWeekIdOrderByStartedAtDescIdDesc(weekId);
    }

    @Transactional(readOnly = true)
    public SchedulingInput currentInput(Long weekId) {
        return inputFactory.build(weeks.findWithOverridesById(weekId).orElseThrow());
    }

    void execute(Long runId) {
        SolverRun pending = runs.findById(runId).orElseThrow();
        SchedulingInput input;
        try {
            input = tx.execute(status -> inputFactory.build(weeks.findWithOverridesById(pending.getWeekId()).orElseThrow()));
        } catch (RuntimeException e) {
            log.error("Building solver input for run {} failed", runId, e);
            tx.executeWithoutResult(status -> runs.findById(runId).orElseThrow().finish("ERROR", Instant.now(clock), 0, 0,
                    null, toJson(List.of(Map.of("severity", "ERROR", "message", "Could not read the week: " + e.getMessage()))), "[]"));
            return;
        }
        ScheduleResult result = generator.generate(input);
        tx.executeWithoutResult(status -> save(runId, input, result));
    }

    private void save(Long runId, SchedulingInput input, ScheduleResult result) {
        SolverRun run = runs.findById(runId).orElseThrow();
        ScheduleWeek week = weeks.findForUpdate(run.getWeekId()).orElseThrow();
        String inputJson = new WeekFiles().write(input, "Week " + week.isoWeek() + " (" + week.getWeekStart() + ")");
        run.finish(result.status().name(), Instant.now(clock), result.durationMs(), result.objectiveValue(), inputJson,
                toJson(result.diagnostics().stream().map(GenerationService::diagnostic).toList()),
                toJson(result.gaps().stream().map(g -> gap(input, g)).toList()));

        if (result.hasSchedule()) {
            assignments.deleteUnlocked(week.getId());
            Instant now = Instant.now(clock);
            for (Shift shift : result.shifts()) {
                if (input.locked().contains(shift)) {
                    continue;
                }
                assignments.save(new ShiftAssignment(week.getId(), Long.valueOf(shift.employeeId()), shift.date(),
                        shift.start(), shift.end(), ShiftAssignment.Source.SOLVER, false, run.getId(), now));
            }
            week.markDraft();
        }
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", result.status().name());
        after.put("shifts", result.shifts().size());
        after.put("gaps", result.gaps().size());
        after.put("seconds", Math.round(result.durationMs() / 100.0) / 10.0);
        audit.record(AuditAction.SCHEDULE_GENERATED,
                new Target("WEEK", String.valueOf(week.getId()), "Week " + week.isoWeek(), week.getWeekStart()), null, after);
    }

    private static Map<String, Object> diagnostic(Diagnostic d) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("severity", d.severity().name());
        map.put("code", d.code());
        map.put("date", d.date() == null ? null : d.date().toString());
        map.put("message", d.message());
        return map;
    }

    private static Map<String, Object> gap(SchedulingInput input, Gap g) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("date", g.date().toString());
        map.put("kind", g.kind().name());
        map.put("message", Labels.day(g.date()) + " " + SchedulePrinter.describe(input, g));
        return map;
    }

    private String toJson(Object value) {
        return json.writeValueAsString(value);
    }
}
