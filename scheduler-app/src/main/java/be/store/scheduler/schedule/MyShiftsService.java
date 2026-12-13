package be.store.scheduler.schedule;

import be.store.scheduler.employee.Employee;
import be.store.scheduler.employee.EmployeeRepository;
import be.store.scheduler.rules.StoreSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class MyShiftsService {

    private final ScheduleWeekRepository weeks;
    private final ShiftAssignmentRepository assignments;
    private final EmployeeRepository employees;
    private final StoreSettingsRepository settings;
    private final Clock clock;

    public MyShiftsService(ScheduleWeekRepository weeks, ShiftAssignmentRepository assignments,
                           EmployeeRepository employees, StoreSettingsRepository settings, Clock clock) {
        this.weeks = weeks;
        this.assignments = assignments;
        this.employees = employees;
        this.settings = settings;
        this.clock = clock;
    }

    public record MyShift(LocalDate date, LocalTime start, LocalTime end, int minutes, List<String> colleagues,
                          boolean past, boolean changed) {
    }

    public record TeamShift(String name, LocalTime start, LocalTime end, boolean mine) {
    }

    public record TeamDay(LocalDate date, List<TeamShift> shifts) {
    }

    public record MyWeek(LocalDate monday, int isoWeek, ZonedDateTime publishedAt, LocalDate previous, LocalDate next,
                         List<MyShift> shifts, List<TeamDay> team, int plannedMinutes, int capMinutes) {

        public LocalDate sunday() {
            return monday.plusDays(6);
        }
    }

    @Transactional(readOnly = true)
    public Optional<MyWeek> week(Long employeeId, LocalDate requested) {
        List<ScheduleWeek> published = weeks.findByStatusOrderByWeekStartAsc(WeekStatus.PUBLISHED);
        if (published.isEmpty()) {
            return Optional.empty();
        }
        LocalDate today = LocalDate.now(clock);
        LocalDate wanted = Weeks.mondayOf(requested == null ? today : requested);
        int index = published.size() - 1;
        for (int i = 0; i < published.size(); i++) {
            if (!published.get(i).getWeekStart().isBefore(wanted)) {
                index = i;
                break;
            }
        }
        ScheduleWeek week = published.get(index);
        List<ShiftAssignment> all = assignments.findByWeekIdOrderByDateAscStartTimeAsc(week.getId());
        Map<Long, Employee> people = employees.findAllById(all.stream().map(ShiftAssignment::getEmployeeId).distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, e -> e));

        List<MyShift> mine = all.stream().filter(a -> a.getEmployeeId().equals(employeeId)).map(a -> new MyShift(
                a.getDate(), a.getStartTime(), a.getEndTime(), a.minutes(), all.stream()
                .filter(o -> !o.getEmployeeId().equals(employeeId) && o.getDate().equals(a.getDate())
                        && o.getStartTime().isBefore(a.getEndTime()) && a.getStartTime().isBefore(o.getEndTime()))
                .map(o -> people.get(o.getEmployeeId()).getFirstName()).toList(),
                a.getDate().isBefore(today), a.isChangedAfterPublish())).toList();

        List<TeamDay> team = new ArrayList<>();
        for (int d = 0; d < 7; d++) {
            LocalDate date = week.getWeekStart().plusDays(d);
            team.add(new TeamDay(date, all.stream().filter(a -> a.getDate().equals(date))
                    .map(a -> new TeamShift(people.get(a.getEmployeeId()).shortName(), a.getStartTime(), a.getEndTime(),
                            a.getEmployeeId().equals(employeeId))).toList()));
        }

        Integer personalMax = employees.findById(employeeId).orElseThrow().getMaxMinutesPerWeek();
        int cap = personalMax != null ? personalMax : settings.current().getDefaultMaxMinutesPerWeek();
        return Optional.of(new MyWeek(week.getWeekStart(), week.isoWeek(), week.getPublishedAt().atZone(Weeks.ZONE),
                index == 0 ? null : published.get(index - 1).getWeekStart(),
                index == published.size() - 1 ? null : published.get(index + 1).getWeekStart(),
                mine, team, mine.stream().mapToInt(MyShift::minutes).sum(), cap));
    }
}
