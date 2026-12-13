package be.store.scheduler.scheduling.model;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;

public record DayPlan(
        LocalDate date,
        LocalTime opensAt,
        LocalTime closesAt,
        List<CoverageNeed> needs,
        String openingSkill,
        String closingSkill) {

    public DayPlan {
        Objects.requireNonNull(date, "date");
        Objects.requireNonNull(opensAt, "opensAt");
        Objects.requireNonNull(closesAt, "closesAt");
        if (!closesAt.isAfter(opensAt)) {
            throw new IllegalArgumentException(date + ": closing time must be after opening time");
        }
        needs = needs == null ? List.of() : List.copyOf(needs);
    }

    public int neededAt(LocalTime start, LocalTime end) {
        int needed = 0;
        for (CoverageNeed need : needs) {
            if (need.start().isBefore(end) && start.isBefore(need.end())) {
                needed = Math.max(needed, need.minPeople());
            }
        }
        return needed;
    }

    public List<String> skillsNeededAt(LocalTime start, LocalTime end) {
        return needs.stream()
                .filter(n -> n.skill() != null && n.start().isBefore(end) && start.isBefore(n.end()))
                .map(CoverageNeed::skill).distinct().sorted().toList();
    }

    public record CoverageNeed(LocalTime start, LocalTime end, int minPeople, String skill) {

        public CoverageNeed(LocalTime start, LocalTime end, int minPeople) {
            this(start, end, minPeople, null);
        }

        public CoverageNeed {
            if (!end.isAfter(start)) {
                throw new IllegalArgumentException("Coverage need must end after it starts");
            }
            if (minPeople < 0) {
                throw new IllegalArgumentException("minPeople must be >= 0");
            }
        }
    }
}
