package be.store.scheduler.scheduling.solver;

import be.store.scheduler.scheduling.model.ScheduleResult;
import be.store.scheduler.scheduling.model.SchedulingInput;

public interface ScheduleGenerator {

    ScheduleResult generate(SchedulingInput input);
}
