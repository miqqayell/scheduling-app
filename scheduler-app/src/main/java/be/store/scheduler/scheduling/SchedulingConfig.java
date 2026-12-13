package be.store.scheduler.scheduling;

import be.store.scheduler.scheduling.solver.CpSatScheduleGenerator;
import be.store.scheduler.scheduling.solver.ScheduleGenerator;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;
import java.time.Instant;

@Configuration(proxyBeanMethods = false)
public class SchedulingConfig {

    @Bean
    ScheduleGenerator scheduleGenerator() {
        return new CpSatScheduleGenerator();
    }

    @Bean
    TaskExecutor solverExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(10);
        executor.setThreadNamePrefix("solver-");
        executor.initialize();
        return executor;
    }

    @Bean
    TaskExecutor mailExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setThreadNamePrefix("mail-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }

    @Bean
    ApplicationRunner failInterruptedSolverRuns(SolverRunRepository runs, PlatformTransactionManager tm, Clock clock) {
        return (ApplicationArguments args) -> new TransactionTemplate(tm)
                .executeWithoutResult(status -> runs.failRunning(Instant.now(clock)));
    }
}
