package be.store.scheduler.schedule;

import be.store.scheduler.common.AppProperties;
import be.store.scheduler.employee.Employee;
import be.store.scheduler.mail.MailService;
import be.store.scheduler.mail.OutgoingMail;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

@Component
public class ScheduleMails {

    private static final Logger log = LoggerFactory.getLogger(ScheduleMails.class);

    private final MailService mailService;
    private final MessageSource messages;
    private final AppProperties properties;
    private final TaskExecutor executor;

    public ScheduleMails(MailService mailService, MessageSource messages, AppProperties properties, TaskExecutor mailExecutor) {
        this.mailService = mailService;
        this.messages = messages;
        this.properties = properties;
        this.executor = mailExecutor;
    }

    public void published(Employee employee, ScheduleWeek week, List<ShiftAssignment> shifts) {
        String isoWeek = String.valueOf(week.isoWeek());
        String link = properties.baseUrl() + "/my-shifts?week=" + week.getWeekStart();
        if (shifts.isEmpty()) {
            send(employee, text("mail.published.subject", isoWeek),
                    text("mail.published.none", employee.getFirstName(), isoWeek, link));
            return;
        }
        StringBuilder lines = new StringBuilder();
        shifts.forEach(s -> lines.append("- ").append(shift(s.getDate(), s.getStartTime(), s.getEndTime())).append('\n'));
        send(employee, text("mail.published.subject", isoWeek),
                text("mail.published.body", employee.getFirstName(), isoWeek, lines.toString(), link));
    }

    public void unpublished(Employee employee, ScheduleWeek week) {
        String isoWeek = String.valueOf(week.isoWeek());
        send(employee, text("mail.unpublished.subject", isoWeek),
                text("mail.unpublished.body", employee.getFirstName(), isoWeek));
    }

    public void fillInAvailability(Employee employee, LocalDate monday, ZonedDateTime deadline) {
        String isoWeek = String.valueOf(Weeks.isoWeek(monday));
        DateTimeFormatter day = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
        send(employee, text("mail.reminder.subject", isoWeek), text("mail.reminder.body", employee.getFirstName(), isoWeek,
                monday.format(day) + " – " + monday.plusDays(6).format(day),
                deadline.format(DateTimeFormatter.ofPattern("EEEE d MMMM, HH:mm", Locale.ENGLISH)),
                properties.baseUrl() + "/availability?month=" + YearMonth.from(monday)));
    }

    public void changed(Employee employee, ScheduleWeek week, String changeKey, Object... arguments) {
        send(employee, text("mail.changed.subject"), text("mail.changed.body", employee.getFirstName(),
                text(changeKey, arguments), properties.baseUrl() + "/my-shifts?week=" + week.getWeekStart()));
    }

    public void requested(Employee employee, ShiftRequest request) {
        send(employee, text("mail.request.subject"), text("mail.request.body", employee.getFirstName(),
                shift(request.getDate(), request.getStartTime(), request.getEndTime()), properties.baseUrl() + "/notifications"));
    }

    public void answered(Employee manager, Employee employee, ShiftRequest request, boolean accepted) {
        String key = accepted ? "mail.answer.accepted" : "mail.answer.declined";
        send(manager, text(key + ".subject", employee.shortName()), text(key + ".body", manager.getFirstName(),
                employee.fullName(), shift(request.getDate(), request.getStartTime(), request.getEndTime()),
                properties.baseUrl() + "/admin/weeks/" + request.getWeekId() + "/days/" + request.getDate()));
    }

    public static String shift(LocalDate date, LocalTime start, LocalTime end) {
        return date.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)) + ", " + start + "–" + end;
    }

    private String text(String key, Object... arguments) {
        return messages.getMessage(key, arguments, LocaleContextHolder.getLocale());
    }

    private void send(Employee to, String subject, String body) {
        if (!to.isActive()) {
            return;
        }
        OutgoingMail mail = new OutgoingMail(to.getEmail(), subject, body);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                executor.execute(() -> {
                    try {
                        mailService.send(mail);
                    } catch (RuntimeException e) {
                        log.error("Mail '{}' could not be sent: {}", subject, e.getMessage());
                    }
                });
            }
        });
    }
}
