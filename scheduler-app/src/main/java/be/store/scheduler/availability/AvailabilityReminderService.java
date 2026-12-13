package be.store.scheduler.availability;

import be.store.scheduler.audit.AuditAction;
import be.store.scheduler.audit.AuditService;
import be.store.scheduler.audit.AuditService.Target;
import be.store.scheduler.availability.AvailabilityViews.MatrixRow;
import be.store.scheduler.common.BusinessRuleException;
import be.store.scheduler.employee.Employee;
import be.store.scheduler.employee.EmployeeRepository;
import be.store.scheduler.schedule.ScheduleMails;
import be.store.scheduler.schedule.StoreCalendar;
import be.store.scheduler.schedule.Weeks;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class AvailabilityReminderService {

    private final AvailabilityReminderRepository reminders;
    private final AvailabilityService availability;
    private final AvailabilityWeekRepository weekStates;
    private final EmployeeRepository employees;
    private final StoreCalendar calendar;
    private final ScheduleMails mails;
    private final AuditService audit;
    private final Clock clock;

    public AvailabilityReminderService(AvailabilityReminderRepository reminders, AvailabilityService availability,
                                       AvailabilityWeekRepository weekStates, EmployeeRepository employees,
                                       StoreCalendar calendar, ScheduleMails mails, AuditService audit, Clock clock) {
        this.reminders = reminders;
        this.availability = availability;
        this.weekStates = weekStates;
        this.employees = employees;
        this.calendar = calendar;
        this.mails = mails;
        this.audit = audit;
        this.clock = clock;
    }

    public record OpenReminder(LocalDate monday, int isoWeek, ZonedDateTime deadline) {

        public LocalDate sunday() {
            return monday.plusDays(6);
        }
    }

    @Transactional
    public int remindMissing(LocalDate monday) {
        if (monday.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new IllegalArgumentException("Week must start on a Monday");
        }
        if (!availability.weekOpenForStudents(monday)) {
            throw new BusinessRuleException("reminder.error.closed");
        }
        List<Long> missing = availability.matrix(monday).missing().stream().map(MatrixRow::employeeId).toList();
        List<Employee> recipients = employees.findAllById(missing).stream().filter(Employee::canLogIn).toList();
        if (recipients.isEmpty()) {
            throw new BusinessRuleException("reminder.error.nobody");
        }
        ZonedDateTime deadline = calendar.deadlineFor(monday).atZone(Weeks.ZONE);
        recipients.forEach(e -> mails.fillInAvailability(e, monday, deadline));
        reminders.save(new AvailabilityReminder(monday, recipients.size(), Instant.now(clock)));
        audit.record(AuditAction.AVAILABILITY_REMINDER_SENT,
                new Target("WEEK", null, "Week " + Weeks.isoWeek(monday), monday), null,
                Map.of("notified", recipients.size()));
        return recipients.size();
    }

    @Transactional(readOnly = true)
    public Optional<ZonedDateTime> lastSent(LocalDate monday) {
        return reminders.findFirstByWeekStartOrderBySentAtDesc(monday).map(r -> r.getSentAt().atZone(Weeks.ZONE));
    }

    @Transactional(readOnly = true)
    public List<OpenReminder> openFor(Long employeeId) {
        return reminders.remindedWeeksFrom(Weeks.mondayOf(LocalDate.now(clock))).stream()
                .filter(availability::weekOpenForStudents)
                .filter(monday -> weekStates.findById(new AvailabilityWeek.Key(employeeId, monday))
                        .filter(AvailabilityWeek::isSubmitted).isEmpty())
                .map(monday -> new OpenReminder(monday, Weeks.isoWeek(monday), calendar.deadlineFor(monday).atZone(Weeks.ZONE)))
                .toList();
    }
}
