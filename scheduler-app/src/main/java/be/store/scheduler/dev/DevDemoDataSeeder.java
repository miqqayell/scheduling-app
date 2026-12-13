package be.store.scheduler.dev;

import be.store.scheduler.availability.AvailabilitySlot;
import be.store.scheduler.availability.AvailabilitySlotRepository;
import be.store.scheduler.availability.AvailabilityWeek;
import be.store.scheduler.availability.AvailabilityWeekRepository;
import be.store.scheduler.employee.Employee;
import be.store.scheduler.employee.EmployeeRepository;
import be.store.scheduler.employee.Role;
import be.store.scheduler.employee.Skill;
import be.store.scheduler.employee.SkillRepository;
import be.store.scheduler.rules.CoverageRule;
import be.store.scheduler.rules.CoverageRuleRepository;
import be.store.scheduler.schedule.DayHours;
import be.store.scheduler.schedule.StoreCalendar;
import be.store.scheduler.schedule.Weeks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

@Component
@Profile("dev")
@Order(10)
public class DevDemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DevDemoDataSeeder.class);
    private static final String DOMAIN = "@demo.local";
    private static final int WEEKS = 5;

    private final EmployeeRepository employees;
    private final SkillRepository skills;
    private final AvailabilitySlotRepository slots;
    private final AvailabilityWeekRepository weekStates;
    private final CoverageRuleRepository coverageRules;
    private final StoreCalendar calendar;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final String demoPassword;

    public DevDemoDataSeeder(EmployeeRepository employees, SkillRepository skills, AvailabilitySlotRepository slots,
                             AvailabilityWeekRepository weekStates, CoverageRuleRepository coverageRules,
                             StoreCalendar calendar, PasswordEncoder passwordEncoder, Clock clock,
                             @Value("${app.demo.password:}") String demoPassword) {
        this.employees = employees;
        this.skills = skills;
        this.slots = slots;
        this.weekStates = weekStates;
        this.coverageRules = coverageRules;
        this.calendar = calendar;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.demoPassword = demoPassword;
    }

    private record Person(String first, String last, Role role, Set<String> skills, boolean core,
                          Map<Integer, String[]> pattern, boolean skipsNextWeek) {
    }

    private static Map<Integer, String[]> week(Object... dayAndRanges) {
        Map<Integer, String[]> map = new java.util.HashMap<>();
        for (int i = 0; i < dayAndRanges.length; i += 2) {
            map.put((Integer) dayAndRanges[i], ((String) dayAndRanges[i + 1]).split(","));
        }
        return map;
    }

    private static final List<Person> TEAM = List.of(
            new Person("Lena", "Maes", Role.SENIOR_STUDENT, Set.of("OPEN", "CLOSE", "CASH_COUNT", "BAKERY"), true,
                    week(0, "05:30-14:00", 1, "05:30-14:00", 3, "05:30-14:00", 5, "06:30-21:00"), false),
            new Person("Omar", "Haddad", Role.SENIOR_STUDENT, Set.of("OPEN", "CLOSE", "CASH_COUNT", "BAKERY"), true,
                    week(1, "14:00-21:00", 2, "05:30-21:00", 4, "05:30-14:00", 6, "06:30-21:00"), false),
            new Person("Sofia", "Petrova", Role.SENIOR_STUDENT, Set.of("OPEN", "CASH_COUNT", "BAKERY"), true,
                    week(0, "05:30-12:00", 2, "05:30-12:00", 4, "05:30-21:00", 6, "06:30-14:00"), false),
            new Person("Bram", "Peeters", Role.STUDENT, Set.of("OPEN", "BAKERY"), false,
                    week(1, "05:30-11:00", 3, "05:30-11:00", 5, "06:30-13:00"), false),
            new Person("Nina", "Kowalski", Role.STUDENT, Set.of("CLOSE", "CASH_COUNT", "BAKERY"), false,
                    week(0, "15:00-21:00", 2, "15:00-21:00", 3, "16:00-21:00", 5, "14:00-21:00"), false),
            new Person("Jules", "Martin", Role.STUDENT, Set.of("BAKERY", "CLOSE"), false,
                    week(0, "14:00-21:00", 4, "15:00-21:00", 6, "12:00-21:00"), false),
            new Person("Amira", "Benali", Role.STUDENT, Set.of(), false,
                    week(0, "10:00-16:00", 1, "10:00-16:00", 3, "09:00-16:00"), false),
            new Person("Tom", "Janssens", Role.STUDENT, Set.of(), false,
                    week(1, "16:00-21:00", 2, "16:00-21:00", 4, "16:00-21:00", 5, "15:00-21:00"), true),
            new Person("Yara", "De Smet", Role.STUDENT, Set.of("BAKERY"), false,
                    week(2, "10:00-15:00", 4, "11:00-17:00", 5, "08:00-15:00", 6, "10:00-16:00"), false),
            new Person("Lucas", "Novak", Role.STUDENT, Set.of("BAKERY"), false,
                    week(0, "11:00-16:00", 2, "13:00-17:00", 3, "13:00-21:00"), false),
            new Person("Emma", "Claes", Role.STUDENT, Set.of("BAKERY"), false,
                    week(1, "08:00-14:00", 3, "07:00-15:00", 5, "13:00-21:00", 6, "13:00-21:00"), true),
            new Person("Ilias", "Aziz", Role.STUDENT, Set.of("CLOSE", "BAKERY"), false,
                    week(0, "16:00-21:00", 1, "16:30-21:00", 4, "14:00-21:00", 6, "14:00-21:00"), false));

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (demoPassword == null || demoPassword.isBlank()) {
            log.info("DEMO_PASSWORD not set; no demo team created");
            return;
        }
        if (employees.findByEmailIgnoreCase("lena.maes" + DOMAIN).isPresent()) {
            return;
        }
        Instant now = Instant.now(clock);
        String hash = passwordEncoder.encode(demoPassword);
        LocalDate thisMonday = Weeks.mondayOf(LocalDate.now(clock));
        Random random = new Random(42);

        for (Person p : TEAM) {
            Employee e = new Employee(p.first(), p.last(), (p.first() + "." + p.last()).toLowerCase().replace(" ", "") + DOMAIN,
                    p.role(), now);
            e.setPassword(hash);
            e.acceptPrivacyNotice(now);
            e.setCoreStaff(p.core());
            if (p.core()) {
                e.setMinMinutesPerWeek(12 * 60);
            }
            for (String code : p.skills()) {
                Skill skill = skills.findByCode(code).orElseThrow();
                e.getSkills().add(skill);
            }
            employees.save(e);

            for (int w = 0; w < WEEKS; w++) {
                LocalDate monday = thisMonday.plusWeeks(w);
                if (w == 1 && p.skipsNextWeek()) {
                    continue;
                }
                Map<LocalDate, DayHours> hours = calendar.hoursBetween(monday, monday.plusDays(6));
                for (Map.Entry<Integer, String[]> day : p.pattern().entrySet()) {
                    if (random.nextInt(10) == 0) {
                        continue;
                    }
                    LocalDate date = monday.plusDays(day.getKey());
                    for (String range : day.getValue()) {
                        String[] parts = range.split("-");
                        LocalTime start = LocalTime.parse(parts[0]);
                        LocalTime end = LocalTime.parse(parts[1]);
                        DayHours h = hours.get(date);
                        if (start.isBefore(h.opensAt())) {
                            start = h.opensAt();
                        }
                        if (end.isAfter(h.closesAt())) {
                            end = h.closesAt();
                        }
                        slots.save(new AvailabilitySlot(e.getId(), date, start, end, random.nextInt(4) == 0, now));
                    }
                }
                AvailabilityWeek state = new AvailabilityWeek(e.getId(), monday, now);
                if (w <= 2) {
                    state.submit(now);
                }
                weekStates.save(state);
            }
        }
        if (coverageRules.count() == 0) {
            addCoverage(now);
        }
        log.info("Demo team created ({} people, password from DEMO_PASSWORD)", TEAM.size());
    }

    private void addCoverage(Instant now) {
        Skill bakery = skills.findByCode("BAKERY").orElseThrow();
        coverageRules.save(new CoverageRule(EnumSet.allOf(DayOfWeek.class), LocalTime.of(5, 30), LocalTime.of(21, 0), 1, bakery, now));
        busy(DayOfWeek.TUESDAY, "10:00", "14:00", now);
        busy(DayOfWeek.WEDNESDAY, "15:00", "21:00", now);
        busy(DayOfWeek.THURSDAY, "09:00", "10:30", now);
        busy(DayOfWeek.FRIDAY, "16:00", "17:00", now);
        busy(DayOfWeek.SATURDAY, "08:00", "15:00", now);
        busy(DayOfWeek.SUNDAY, "10:30", "16:00", now);
    }

    private void busy(DayOfWeek day, String from, String to, Instant now) {
        coverageRules.save(new CoverageRule(EnumSet.of(day), LocalTime.parse(from), LocalTime.parse(to), 2, null, now));
    }
}
