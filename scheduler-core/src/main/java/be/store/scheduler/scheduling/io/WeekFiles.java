package be.store.scheduler.scheduling.io;

import be.store.scheduler.scheduling.model.AvailabilitySlot;
import be.store.scheduler.scheduling.model.DayOff;
import be.store.scheduler.scheduling.model.DayPlan;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.Settings;
import be.store.scheduler.scheduling.model.Shift;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public final class WeekFiles {

    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");
    private static final String[] KEYS = {"MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"};

    private final ObjectMapper mapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .enable(SerializationFeature.INDENT_OUTPUT)
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true);

    public SchedulingInput load(Path path) throws IOException {
        try (InputStream in = Files.newInputStream(path)) {
            return load(in);
        }
    }

    public SchedulingInput load(InputStream in) throws IOException {
        return toInput(mapper.readValue(in, WeekFile.class));
    }

    public String write(SchedulingInput input, String description) {
        try {
            return mapper.writeValueAsString(toFile(input, description));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public SchedulingInput toInput(WeekFile file) {
        if (file.weekStart() == null || file.weekStart().getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new IllegalArgumentException("weekStart must be a Monday");
        }
        Settings settings = toSettings(file.settings());
        List<DayPlan> days = new ArrayList<>();
        if (file.days() != null) {
            file.days().forEach((key, day) -> {
                LocalDate date = date(file.weekStart(), key);
                LocalTime[] hours = range(day.hours(), null, null, key + " hours");
                List<DayPlan.CoverageNeed> needs = new ArrayList<>();
                for (String need : day.needs() == null ? List.<String>of() : day.needs()) {
                    String[] parts = need.trim().split("\\s+");
                    if (parts.length < 2 || parts.length > 3) {
                        throw new IllegalArgumentException(key + ": need '" + need
                                + "' must look like '05:30-21:00 1' or '05:30-21:00 1 BAKERY'");
                    }
                    LocalTime[] r = range(parts[0], hours[0], hours[1], key + " need");
                    needs.add(new DayPlan.CoverageNeed(r[0], r[1], Integer.parseInt(parts[1]),
                            parts.length == 3 ? parts[2] : null));
                }
                days.add(new DayPlan(date, hours[0], hours[1], needs, file.openingSkill(), file.closingSkill()));
            });
        }
        days.sort(Comparator.comparing(DayPlan::date));
        Map<LocalDate, DayPlan> byDate = new HashMap<>();
        days.forEach(d -> byDate.put(d.date(), d));

        List<EmployeeData> employees = new ArrayList<>();
        Set<String> ids = new TreeSet<>();
        for (WeekFile.EmployeeJson e : file.employees() == null ? List.<WeekFile.EmployeeJson>of() : file.employees()) {
            if (!ids.add(e.id())) {
                throw new IllegalArgumentException("Duplicate employee id " + e.id());
            }
            List<AvailabilitySlot> slots = new ArrayList<>();
            if (e.availability() != null) {
                e.availability().forEach((key, tokens) -> {
                    LocalDate date = date(file.weekStart(), key);
                    DayPlan day = byDate.get(date);
                    LocalTime opens = day == null ? LocalTime.MIN : day.opensAt();
                    LocalTime closes = day == null ? LocalTime.of(23, 59) : day.closesAt();
                    for (String token : tokens) {
                        String t = token.trim();
                        boolean preferred = t.endsWith("*");
                        t = preferred ? t.substring(0, t.length() - 1).trim() : t;
                        LocalTime[] r = t.equalsIgnoreCase("all") ? new LocalTime[]{opens, closes}
                                : range(t, opens, closes, e.id() + " " + key);
                        slots.add(new AvailabilitySlot(date, r[0], r[1], preferred));
                    }
                });
            }
            employees.add(new EmployeeData(e.id(), e.name(), e.skills() == null ? Set.of() : Set.copyOf(e.skills()),
                    minutes(e.minHoursPerWeek()), minutes(e.maxHoursPerWeek()), Boolean.TRUE.equals(e.coreStaff()),
                    e.active() == null || e.active(), e.submitted() == null || e.submitted(),
                    e.approvedOvertimeMinutes() == null ? 0 : e.approvedOvertimeMinutes(), slots));
        }

        List<Shift> locked = new ArrayList<>();
        for (WeekFile.LockJson l : file.locked() == null ? List.<WeekFile.LockJson>of() : file.locked()) {
            if (!ids.contains(l.employee())) {
                throw new IllegalArgumentException("Locked shift for unknown employee " + l.employee());
            }
            locked.add(new Shift(l.employee(), date(file.weekStart(), l.day()), LocalTime.parse(l.from()), LocalTime.parse(l.to())));
        }
        List<DayOff> daysOff = new ArrayList<>();
        for (WeekFile.DayOffJson d : file.daysOff() == null ? List.<WeekFile.DayOffJson>of() : file.daysOff()) {
            if (!ids.contains(d.employee())) {
                throw new IllegalArgumentException("Day off for unknown employee " + d.employee());
            }
            daysOff.add(new DayOff(d.employee(), date(file.weekStart(), d.day())));
        }
        return new SchedulingInput(days, employees, locked, daysOff, file.skills(), settings);
    }

    public WeekFile toFile(SchedulingInput input, String description) {
        LocalDate monday = input.days().stream().map(DayPlan::date).min(Comparator.naturalOrder())
                .map(d -> d.minusDays(d.getDayOfWeek().getValue() - 1L)).orElseThrow();
        Settings s = input.settings();
        Map<String, WeekFile.DayJson> days = new LinkedHashMap<>();
        String opening = null;
        String closing = null;
        for (DayPlan d : input.days()) {
            List<String> needs = d.needs().stream()
                    .map(n -> fmt(n.start()) + "-" + fmt(n.end()) + " " + n.minPeople()
                            + (n.skill() == null ? "" : " " + n.skill())).toList();
            days.put(key(d.date()), new WeekFile.DayJson(fmt(d.opensAt()) + "-" + fmt(d.closesAt()), needs));
            opening = opening == null ? d.openingSkill() : opening;
            closing = closing == null ? d.closingSkill() : closing;
        }
        List<WeekFile.EmployeeJson> employees = new ArrayList<>();
        for (EmployeeData e : input.employees()) {
            Map<String, List<String>> availability = new LinkedHashMap<>();
            for (AvailabilitySlot a : e.availability().stream()
                    .sorted(Comparator.comparing(AvailabilitySlot::date).thenComparing(AvailabilitySlot::start)).toList()) {
                DayPlan day = input.day(a.date()).orElse(null);
                String token;
                boolean fromOpening = day != null && !a.start().isAfter(day.opensAt());
                boolean untilClosing = day != null && !a.end().isBefore(day.closesAt());
                if (fromOpening && untilClosing) {
                    token = "all";
                } else if (untilClosing) {
                    token = fmt(a.start()) + "-";
                } else if (fromOpening) {
                    token = "-" + fmt(a.end());
                } else {
                    token = fmt(a.start()) + "-" + fmt(a.end());
                }
                availability.computeIfAbsent(key(a.date()), k -> new ArrayList<>()).add(token + (a.preferred() ? "*" : ""));
            }
            employees.add(new WeekFile.EmployeeJson(e.id(), e.name(), e.skills().stream().sorted().toList(),
                    e.coreStaff() ? true : null, hours(e.minMinutesPerWeek()), hours(e.maxMinutesPerWeek()),
                    e.active() ? null : false, e.submitted() ? null : false,
                    e.approvedOvertimeMinutes() == 0 ? null : e.approvedOvertimeMinutes(), availability));
        }
        List<WeekFile.LockJson> locked = input.locked().stream()
                .map(l -> new WeekFile.LockJson(l.employeeId(), key(l.date()), fmt(l.start()), fmt(l.end()))).toList();
        List<WeekFile.DayOffJson> daysOff = input.daysOff().stream()
                .map(d -> new WeekFile.DayOffJson(d.employeeId(), key(d.date()))).toList();
        WeekFile.SettingsJson settings = new WeekFile.SettingsJson(s.slotMinutes(), hours(s.minShiftMinutes()),
                hours(s.maxShiftMinutes()), hours(s.usualMinShiftMinutes()), hours(s.usualMaxShiftMinutes()),
                hours(s.defaultMaxMinutesPerWeek()), hours(s.maxMinutesPerDay()),
                hours(s.minRestMinutes()), s.maxConsecutiveDays(), s.solverTimeLimitSeconds());
        return new WeekFile(description, monday, settings, opening, closing,
                input.skillNames().isEmpty() ? null : new java.util.TreeMap<>(input.skillNames()), days, employees,
                locked.isEmpty() ? null : locked, daysOff.isEmpty() ? null : daysOff);
    }

    private static Settings toSettings(WeekFile.SettingsJson json) {
        Settings d = Settings.defaults();
        if (json == null) {
            return d;
        }
        return new Settings(
                json.slotMinutes() != null ? json.slotMinutes() : d.slotMinutes(),
                json.minShiftHours() != null ? minutes(json.minShiftHours()) : d.minShiftMinutes(),
                json.maxShiftHours() != null ? minutes(json.maxShiftHours()) : d.maxShiftMinutes(),
                json.usualMinShiftHours() != null ? minutes(json.usualMinShiftHours()) : d.usualMinShiftMinutes(),
                json.usualMaxShiftHours() != null ? minutes(json.usualMaxShiftHours()) : d.usualMaxShiftMinutes(),
                json.maxHoursPerWeek() != null ? minutes(json.maxHoursPerWeek()) : d.defaultMaxMinutesPerWeek(),
                json.maxHoursPerDay() != null ? minutes(json.maxHoursPerDay()) : d.maxMinutesPerDay(),
                json.minRestHours() != null ? minutes(json.minRestHours()) : d.minRestMinutes(),
                json.maxConsecutiveDays() != null ? json.maxConsecutiveDays() : d.maxConsecutiveDays(),
                json.timeLimitSeconds() != null ? json.timeLimitSeconds() : d.solverTimeLimitSeconds(),
                0, d.weights());
    }

    private static LocalTime[] range(String text, LocalTime opens, LocalTime closes, String where) {
        if (text == null || !text.contains("-")) {
            throw new IllegalArgumentException(where + ": '" + text + "' must look like HH:mm-HH:mm");
        }
        String[] parts = text.split("-", -1);
        LocalTime start = parts[0].isBlank() ? opens : LocalTime.parse(parts[0].trim());
        LocalTime end = parts[1].isBlank() ? closes : LocalTime.parse(parts[1].trim());
        if (start == null || end == null || !end.isAfter(start)) {
            throw new IllegalArgumentException(where + ": '" + text + "' is not a valid time range");
        }
        return new LocalTime[]{start, end};
    }

    private static LocalDate date(LocalDate monday, String key) {
        for (int i = 0; i < KEYS.length; i++) {
            if (KEYS[i].equalsIgnoreCase(key)) {
                return monday.plusDays(i);
            }
        }
        throw new IllegalArgumentException("Unknown day key " + key + " (use MON..SUN)");
    }

    private static String key(LocalDate date) {
        return KEYS[date.getDayOfWeek().getValue() - 1];
    }

    private static String fmt(LocalTime time) {
        return time.format(HH_MM);
    }

    private static Integer minutes(Double hours) {
        return hours == null ? null : (int) Math.round(hours * 60);
    }

    private static Double hours(Integer minutes) {
        return minutes == null ? null : minutes / 60.0;
    }
}
