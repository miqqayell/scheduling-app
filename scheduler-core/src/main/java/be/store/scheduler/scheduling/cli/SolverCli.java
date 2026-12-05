package be.store.scheduler.scheduling.cli;

import be.store.scheduler.scheduling.io.WeekFileLoader;
import be.store.scheduler.scheduling.model.ScheduleResult;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.solver.CpSatScheduleGenerator;
import be.store.scheduler.scheduling.validation.HardConstraintValidator;
import be.store.scheduler.scheduling.validation.Violation;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Phase 0 proof of concept: load one week from JSON, solve it, print the schedule and any diagnostics.
 *
 * <pre>
 * mvn -q -pl scheduler-core exec:java                                    # uses sample-data/week-51.json
 * mvn -q -pl scheduler-core exec:java -Dexec.args="path/to/week.json 30"  # custom file, 30 s time limit
 * </pre>
 */
public final class SolverCli {

    private SolverCli() {
    }

    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        if (args.length < 1) {
            out.println("Usage: SolverCli <week.json> [timeLimitSeconds]");
            System.exit(2);
        }
        Path file = Path.of(args[0]).toAbsolutePath().normalize();
        if (!Files.isRegularFile(file)) {
            out.println("File not found: " + file);
            out.println("Relative paths are resolved from the folder you run mvn in.");
            out.println("Start from scheduler-core/sample-data/real-week-template.json (copy it, fill it in).");
            return;
        }
        SchedulingInput input;
        try {
            input = new WeekFileLoader().load(file);
        } catch (IOException | IllegalArgumentException e) {
            out.println("Could not read " + file.getFileName() + ":");
            out.println("  " + firstLine(e.getMessage()));
            return;
        }
        if (args.length > 1) {
            input = input.withSettings(input.settings().withTimeLimitSeconds(Integer.parseInt(args[1])));
        }

        ScheduleResult result = new CpSatScheduleGenerator().generate(input);
        List<Violation> violations = result.hasSchedule()
                ? new HardConstraintValidator().validate(input, result.assignments())
                : List.of();

        new SchedulePrinter(out).print(input, result, violations);
    }

    /** Jackson messages include a long source excerpt; the first line says what is wrong and where. */
    private static String firstLine(String message) {
        if (message == null) {
            return "unknown error";
        }
        int nl = message.indexOf('\n');
        return nl > 0 ? message.substring(0, nl) : message;
    }
}
