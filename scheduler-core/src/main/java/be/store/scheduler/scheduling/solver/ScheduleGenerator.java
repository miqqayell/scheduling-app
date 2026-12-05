package be.store.scheduler.scheduling.solver;

import be.store.scheduler.scheduling.model.ScheduleResult;
import be.store.scheduler.scheduling.model.SchedulingInput;

/**
 * Builds a weekly schedule from plain input data. Implementations must never return a schedule
 * with status OPTIMAL/FEASIBLE that breaks a hard rule.
 */
public interface ScheduleGenerator {

    ScheduleResult generate(SchedulingInput input);
}
