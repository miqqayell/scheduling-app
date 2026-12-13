package be.store.scheduler.schedule;

import be.store.scheduler.audit.AuditAction;
import be.store.scheduler.audit.AuditService;
import be.store.scheduler.audit.AuditService.Target;
import be.store.scheduler.availability.AvailabilityService;
import be.store.scheduler.common.BusinessRuleException;
import be.store.scheduler.common.NotFoundException;
import be.store.scheduler.employee.Employee;
import be.store.scheduler.employee.EmployeeRepository;
import be.store.scheduler.employee.Role;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ShiftRequestService {

    private final ShiftRequestRepository requests;
    private final ScheduleWeekRepository weeks;
    private final ShiftAssignmentRepository assignments;
    private final EmployeeRepository employees;
    private final AvailabilityService availability;
    private final StoreCalendar calendar;
    private final ScheduleMails mails;
    private final AuditService audit;
    private final Clock clock;

    public ShiftRequestService(ShiftRequestRepository requests, ScheduleWeekRepository weeks,
                               ShiftAssignmentRepository assignments, EmployeeRepository employees,
                               AvailabilityService availability, StoreCalendar calendar, ScheduleMails mails,
                               AuditService audit, Clock clock) {
        this.requests = requests;
        this.weeks = weeks;
        this.assignments = assignments;
        this.employees = employees;
        this.availability = availability;
        this.calendar = calendar;
        this.mails = mails;
        this.audit = audit;
        this.clock = clock;
    }

    public record RequestView(Long id, LocalDate date, LocalTime start, LocalTime end, ShiftRequest.Status status,
                              boolean canAnswer) {
    }

    @Transactional
    public Employee ask(Long weekId, Long employeeId, LocalDate date, LocalTime start, LocalTime end, Long managerId) {
        ScheduleWeek week = weeks.findForUpdate(weekId)
                .orElseThrow(() -> new NotFoundException("Week " + weekId + " not found"));
        Employee employee = employees.findById(employeeId).filter(Employee::isActive)
                .orElseThrow(() -> new BusinessRuleException("edit.error.inactive"));
        if (date.isBefore(week.getWeekStart()) || date.isAfter(week.weekEnd())) {
            throw new NotFoundException("Date outside week");
        }
        if (date.isBefore(LocalDate.now(clock))) {
            throw new BusinessRuleException("request.error.past");
        }
        DayHours hours = calendar.hoursOn(date);
        if (start == null || end == null || !end.isAfter(start) || start.isBefore(hours.opensAt())
                || end.isAfter(hours.closesAt())) {
            throw new BusinessRuleException("edit.error.times");
        }
        if (assignments.findByWeekIdOrderByDateAscStartTimeAsc(weekId).stream()
                .anyMatch(a -> a.getEmployeeId().equals(employeeId) && a.getDate().equals(date))) {
            throw new BusinessRuleException("edit.error.sameDay");
        }
        if (requests.existsByWeekIdAndEmployeeIdAndDateAndStatus(weekId, employeeId, date, ShiftRequest.Status.PENDING)) {
            throw new BusinessRuleException("request.error.pending");
        }
        ShiftRequest request = requests.save(new ShiftRequest(weekId, employeeId, date, start, end, managerId, Instant.now(clock)));
        mails.requested(employee, request);
        audit.record(AuditAction.SHIFT_REQUESTED, target(week), null, state(employee, request));
        return employee;
    }

    @Transactional
    public void answer(Long requestId, Long employeeId, boolean accept) {
        ShiftRequest request = requests.findForUpdate(requestId).filter(r -> r.getEmployeeId().equals(employeeId))
                .orElseThrow(() -> new NotFoundException("Request not found"));
        if (!request.isPending() || request.getDate().isBefore(LocalDate.now(clock))) {
            throw new BusinessRuleException("request.error.closed");
        }
        Employee employee = employees.findById(employeeId).orElseThrow();
        ScheduleWeek week = weeks.findById(request.getWeekId()).orElseThrow();
        request.respond(accept, Instant.now(clock));
        if (accept) {
            availability.addOnRequest(employeeId, request.getDate(), request.getStartTime(), request.getEndTime());
        }
        audit.recordAs(employee, accept ? AuditAction.SHIFT_REQUEST_ACCEPTED : AuditAction.SHIFT_REQUEST_DECLINED,
                target(week), null, state(employee, request));
        employees.findAllForOverview().stream()
                .filter(m -> m.getRole() == Role.ADMIN && m.canLogIn())
                .forEach(m -> mails.answered(m, employee, request, accept));
    }

    @Transactional(readOnly = true)
    public List<RequestView> forEmployee(Long employeeId) {
        LocalDate today = LocalDate.now(clock);
        return requests.findTop20ByEmployeeIdOrderByIdDesc(employeeId).stream()
                .map(r -> new RequestView(r.getId(), r.getDate(), r.getStartTime(), r.getEndTime(), r.getStatus(),
                        r.isPending() && !r.getDate().isBefore(today)))
                .toList();
    }

    @Transactional(readOnly = true)
    public long openCount(Long employeeId) {
        return requests.countByEmployeeIdAndStatusAndDateGreaterThanEqual(employeeId, ShiftRequest.Status.PENDING,
                LocalDate.now(clock));
    }

    private static Target target(ScheduleWeek week) {
        return new Target("WEEK", String.valueOf(week.getId()), "Week " + week.isoWeek(), week.getWeekStart());
    }

    private static Map<String, Object> state(Employee employee, ShiftRequest r) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("employee", employee.shortName());
        state.put("employeeId", employee.getId());
        state.put("date", r.getDate().toString());
        state.put("start", r.getStartTime().toString());
        state.put("end", r.getEndTime().toString());
        return state;
    }
}
