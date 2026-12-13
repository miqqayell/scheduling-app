package be.store.scheduler.audit;

import be.store.scheduler.schedule.ScheduleWeek;
import be.store.scheduler.schedule.ScheduleWeekRepository;
import be.store.scheduler.schedule.Weeks;
import be.store.scheduler.web.HoursFormat;
import org.springframework.context.MessageSource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class AuditLogViewService {

    private static final int PAGE_SIZE = 50;
    private static final Set<AuditAction> WITH_CHANGES = Set.of(AuditAction.EMPLOYEE_UPDATED, AuditAction.SETTINGS_UPDATED,
            AuditAction.STORE_HOURS_UPDATED, AuditAction.SHIFT_RULES_UPDATED, AuditAction.COVERAGE_RULE_UPDATED,
            AuditAction.WEEK_DAY_HOURS_CHANGED);

    private final AuditLogRepository repository;
    private final ScheduleWeekRepository weeks;
    private final MessageSource messages;
    private final HoursFormat hours;
    private final JsonMapper json;

    public AuditLogViewService(AuditLogRepository repository, ScheduleWeekRepository weeks, MessageSource messages,
                               HoursFormat hours, JsonMapper json) {
        this.repository = repository;
        this.weeks = weeks;
        this.messages = messages;
        this.hours = hours;
        this.json = json;
    }

    public record Row(ZonedDateTime when, String who, String what, List<String> details) {
    }

    public record WeekOption(LocalDate monday, int isoWeek) {
    }

    @Transactional(readOnly = true)
    public Page<Row> page(LocalDate monday, AuditCategory category, int page, Locale locale) {
        List<AuditAction> actions = category == null ? Arrays.asList(AuditAction.values()) : category.actions();
        PageRequest request = PageRequest.of(Math.max(0, page), PAGE_SIZE);
        Page<AuditLogEntry> entries;
        if (monday == null) {
            entries = repository.findByActionInOrderByOccurredAtDescIdDesc(actions, request);
        } else {
            String weekId = weeks.findByWeekStart(monday).map(w -> String.valueOf(w.getId())).orElse("");
            entries = repository.findForWeek(monday, weekId, actions, request);
        }
        return entries.map(e -> row(e, locale));
    }

    @Transactional(readOnly = true)
    public List<WeekOption> weekOptions() {
        return weeks.findAllByOrderByWeekStartDesc().stream()
                .map((ScheduleWeek w) -> new WeekOption(w.getWeekStart(), w.isoWeek())).toList();
    }

    private Row row(AuditLogEntry e, Locale locale) {
        Map<String, Object> before = parse(e.getBeforeState());
        Map<String, Object> after = parse(e.getAfterState());
        Map<String, Object> main = after.isEmpty() ? before : after;
        Object[] arguments = {
                Objects.toString(e.getTargetLabel(), ""),
                Objects.toString(main.get("employee"), ""),
                day(main.get("date"), locale),
                time(main),
                time(before),
                number(main.get("shifts")),
                number(main.get("gaps")),
                number(main.get("notified")),
                Objects.toString(main.get("change"), ""),
                day(before.get("date"), locale),
                Objects.toString(before.get("employee"), "")
        };
        List<String> details = new ArrayList<>();
        if (main.get("warnings") instanceof List<?> warnings) {
            warnings.forEach(w -> details.add(messages.getMessage("log.warning", new Object[]{w}, locale)));
        }
        if (WITH_CHANGES.contains(e.getAction())) {
            details.addAll(changes(before, after, locale));
        }
        return new Row(e.getOccurredAt().atZone(Weeks.ZONE), e.getActorName(),
                messages.getMessage("log." + e.getAction(), arguments, e.getAction().name(), locale), details);
    }

    private List<String> changes(Map<String, Object> before, Map<String, Object> after, Locale locale) {
        Set<String> keys = new LinkedHashSet<>(before.keySet());
        keys.addAll(after.keySet());
        List<String> result = new ArrayList<>();
        for (String key : keys) {
            Object old = before.get(key);
            Object now = after.get(key);
            if (!Objects.equals(old, now) && !key.equals("date")) {
                result.add(label(key, locale) + ": " + value(key, old) + " → " + value(key, now));
            }
        }
        return result;
    }

    private String label(String key, Locale locale) {
        String readable = key.equals(key.toUpperCase(Locale.ROOT))
                ? key.toLowerCase(Locale.ROOT)
                : key.replaceAll("([A-Z])", " $1").toLowerCase(Locale.ROOT);
        return messages.getMessage("log.field." + key, null, readable, locale);
    }

    private String value(String key, Object value) {
        if (value == null || value.equals("")) {
            return "–";
        }
        if (value instanceof Number n && key.contains("Minutes") && !key.equals("slotMinutes")) {
            return hours.format(n.intValue());
        }
        if (value instanceof List<?> list) {
            return list.isEmpty() ? "–" : String.join(", ", list.stream().map(String::valueOf).toList());
        }
        return String.valueOf(value);
    }

    private static String day(Object date, Locale locale) {
        return date == null ? "" : LocalDate.parse(date.toString()).format(DateTimeFormatter.ofPattern("EEE d MMM", locale));
    }

    private static String time(Map<String, Object> state) {
        return state.get("start") == null ? "" : state.get("start") + "–" + state.get("end");
    }

    private static int number(Object value) {
        return value instanceof Number n ? n.intValue() : 0;
    }

    private Map<String, Object> parse(String state) {
        return state == null ? Map.of() : json.readValue(state, new TypeReference<>() {
        });
    }
}
