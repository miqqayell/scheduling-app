package be.store.scheduler.rules;

import be.store.scheduler.audit.AuditAction;
import be.store.scheduler.audit.AuditLogEntry;
import be.store.scheduler.audit.AuditLogRepository;
import be.store.scheduler.employee.SkillRepository;
import be.store.scheduler.schedule.ScheduleWeek;
import be.store.scheduler.schedule.ScheduleWeekRepository;
import be.store.scheduler.schedule.Weeks;
import be.store.scheduler.support.IntegrationTest;
import be.store.scheduler.support.MutableClock;
import be.store.scheduler.support.Sessions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class CoverageAndSettingsIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    MutableClock clock;
    @Autowired
    StoreSettingsRepository settings;
    @Autowired
    StoreDayHoursRepository hours;
    @Autowired
    CoverageRuleRepository rules;
    @Autowired
    SkillRepository skills;
    @Autowired
    AuditLogRepository auditLog;
    @Autowired
    ScheduleWeekRepository weeks;
    @Autowired
    JdbcTemplate jdbc;

    MockHttpSession admin;

    @BeforeEach
    void logIn() throws Exception {
        admin = Sessions.admin(mvc);
    }

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    @Test
    void defaultStoreHoursMatchTheRealStore() {
        assertThat(hours.findById(1).orElseThrow().getOpensAt()).isEqualTo(LocalTime.of(5, 30));
        assertThat(hours.findById(6).orElseThrow().getOpensAt()).isEqualTo(LocalTime.of(6, 30));
        assertThat(hours.findById(7).orElseThrow().getClosesAt()).isEqualTo(LocalTime.of(21, 0));
        assertThat(jdbc.queryForObject("select opens_at::text from store_day_hours where day_of_week = 1", String.class))
                .isEqualTo("05:30:00");
        StoreSettings s = settings.current();
        assertThat(s.getMinShiftMinutes()).isEqualTo(180);
        assertThat(s.getMaxShiftMinutes()).isEqualTo(510);
        assertThat(s.getOpeningSkill().getCode()).isEqualTo("OPEN");
        assertThat(s.getClosingSkill().getCode()).isEqualTo("CLOSE");
    }

    @Test
    void coveragePageShowsHoursAndBusyTimesCanBeManaged() throws Exception {
        mvc.perform(get("/admin/coverage").session(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Store hours")))
                .andExpect(content().string(containsString("value=\"05:30\"")));

        mvc.perform(post("/admin/coverage/rules").session(admin).with(csrf())
                        .param("days", "SATURDAY", "SUNDAY").param("_days", "on")
                        .param("startTime", "11:00").param("endTime", "15:00").param("minPeople", "2")
                        .param("skillId", String.valueOf(skills.findByCode("BAKERY").orElseThrow().getId())))
                .andExpect(redirectedUrl("/admin/coverage"));
        CoverageRule rule = rules.findAllByOrderByStartTimeAscIdAsc().getLast();
        assertThat(rule.getDays()).containsExactly(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);

        mvc.perform(get("/admin/coverage").session(admin))
                .andExpect(content().string(containsString("Sat, Sun")))
                .andExpect(content().string(containsString("at least 2 people")))
                .andExpect(content().string(containsString("someone for Bakery")));

        mvc.perform(post("/admin/coverage/rules").session(admin).with(csrf())
                        .param("_days", "on").param("startTime", "15:00").param("endTime", "11:00").param("minPeople", "2"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Pick at least one day.")))
                .andExpect(content().string(containsString("The end time must be after the start time.")));

        mvc.perform(post("/admin/coverage/rules/{id}/delete", rule.getId()).session(admin).with(csrf()))
                .andExpect(redirectedUrl("/admin/coverage"));
        assertThat(rules.findById(rule.getId())).isEmpty();
        assertThat(auditLog.findByTargetTypeAndTargetIdOrderByIdAsc("COVERAGE_RULE", rule.getId().toString()))
                .extracting(AuditLogEntry::getAction)
                .containsExactly(AuditAction.COVERAGE_RULE_ADDED, AuditAction.COVERAGE_RULE_DELETED);
    }

    private MockHttpServletRequestBuilder hoursRequest(String mondayOpens, String mondayCloses) {
        MockHttpServletRequestBuilder request = post("/admin/coverage/hours").session(admin).with(csrf());
        for (int i = 0; i < 7; i++) {
            DayOfWeek day = DayOfWeek.of(i + 1);
            String opens = i == 0 ? mondayOpens : (i < 5 ? "05:30" : "06:30");
            String closes = i == 0 ? mondayCloses : "21:00";
            request.param("days[" + i + "].day", day.name())
                    .param("days[" + i + "].opensAt", opens)
                    .param("days[" + i + "].closesAt", closes);
        }
        return request;
    }

    @Test
    void storeHoursCanBeChangedAndAreValidated() throws Exception {
        mvc.perform(hoursRequest("21:00", "05:30"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The end time must be after the start time.")));
        assertThat(hours.findById(1).orElseThrow().getOpensAt()).isEqualTo(LocalTime.of(5, 30));

        mvc.perform(hoursRequest("05:00", "21:00")).andExpect(flash().attribute("flashKey", "coverage.flash.hoursSaved"));
        assertThat(hours.findById(1).orElseThrow().getOpensAt()).isEqualTo(LocalTime.of(5, 0));

        mvc.perform(hoursRequest("05:30", "21:00")).andExpect(redirectedUrl("/admin/coverage"));
    }

    @Test
    void shiftRulesAreValidated() throws Exception {
        mvc.perform(post("/admin/coverage/shift-rules").session(admin).with(csrf())
                        .param("minShiftHours", "8").param("maxShiftHours", "4")
                        .param("usualMinShiftHours", "5").param("usualMaxShiftHours", "7").param("slotMinutes", "30")
                        .param("baseMinPeople", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The longest shift can&#39;t be shorter than the shortest shift.")));

        mvc.perform(post("/admin/coverage/shift-rules").session(admin).with(csrf())
                        .param("minShiftHours", "3").param("maxShiftHours", "8.5")
                        .param("usualMinShiftHours", "5").param("usualMaxShiftHours", "7").param("slotMinutes", "15")
                        .param("baseMinPeople", "1")
                        .param("openingSkillId", String.valueOf(skills.findByCode("OPEN").orElseThrow().getId()))
                        .param("closingSkillId", String.valueOf(skills.findByCode("CLOSE").orElseThrow().getId())))
                .andExpect(redirectedUrl("/admin/coverage"));
        assertThat(settings.current().getSlotMinutes()).isEqualTo(15);

        mvc.perform(post("/admin/coverage/shift-rules").session(admin).with(csrf())
                        .param("minShiftHours", "3").param("maxShiftHours", "8.5")
                        .param("usualMinShiftHours", "2").param("usualMaxShiftHours", "9").param("slotMinutes", "30")
                        .param("baseMinPeople", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The usual length must lie between")));

        mvc.perform(post("/admin/coverage/shift-rules").session(admin).with(csrf())
                        .param("minShiftHours", "3").param("maxShiftHours", "8.5")
                        .param("usualMinShiftHours", "5").param("usualMaxShiftHours", "7").param("slotMinutes", "30")
                        .param("baseMinPeople", "1")
                        .param("openingSkillId", String.valueOf(skills.findByCode("OPEN").orElseThrow().getId()))
                        .param("closingSkillId", String.valueOf(skills.findByCode("CLOSE").orElseThrow().getId())))
                .andExpect(redirectedUrl("/admin/coverage"));
    }

    @Test
    void creatingAWeekStoresTheDeadlineFromSettings() throws Exception {
        clock.setLocal(LocalDateTime.of(2027, 4, 1, 9, 0));
        LocalDate monday = LocalDate.of(2027, 4, 12);

        mvc.perform(post("/admin/weeks").session(admin).with(csrf()).param("monday", monday.toString()))
                .andExpect(flash().attribute("flashKey", "week.flash.created"));

        mvc.perform(post("/admin/weeks").session(admin).with(csrf()).param("monday", monday.toString()))
                .andExpect(flash().attribute("flashKey", "week.error.exists"));
        mvc.perform(post("/admin/weeks").session(admin).with(csrf()).param("monday", "2027-03-01"))
                .andExpect(flash().attribute("flashKey", "week.error.past"));

        ScheduleWeek week = weeks.findByWeekStart(monday).orElseThrow();
        assertThat(week.getAvailabilityDeadline().atZone(Weeks.ZONE).toLocalDateTime())
                .isEqualTo(LocalDateTime.of(2027, 4, 7, 20, 0));

        mvc.perform(get("/admin/weeks/{id}", week.getId()).session(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Week 15")))
                .andExpect(content().string(containsString("Opening times this week")));
    }

    @Test
    void settingsAreSavedAndOnlyChangesAreLogged() throws Exception {
        mvc.perform(post("/admin/settings").session(admin).with(csrf())
                        .param("defaultMaxHoursPerWeek", "20").param("maxHoursPerDay", "8.5")
                        .param("maxShiftsPerDay", "2").param("minRestHours", "11").param("maxConsecutiveDays", "5")
                        .param("deadlineDay", "WEDNESDAY").param("deadlineTime", "20:00")
                        .param("reminderHoursBefore", "24, 48,24").param("hoursWarning", "18")
                        .param("availabilityWeeksAhead", "6")
                        .param("solverTimeLimitSeconds", "20").param("weightMinHoursShortfall", "10")
                        .param("weightFairnessDeviation", "2").param("weightPreferredSlot", "1")
                        .param("retentionDays", "365"))
                .andExpect(redirectedUrl("/admin/settings"));

        StoreSettings saved = settings.current();
        assertThat(saved.getMaxMinutesPerDay()).isEqualTo(510);
        assertThat(saved.reminderHours()).containsExactly(48, 24);
        AuditLogEntry entry = auditLog.findByActionOrderByIdAsc(AuditAction.SETTINGS_UPDATED).getLast();
        assertThat(entry.getAfterState()).contains("maxMinutesPerDay").doesNotContain("retentionDays");

        mvc.perform(post("/admin/settings").session(admin).with(csrf())
                        .param("defaultMaxHoursPerWeek", "20").param("maxHoursPerDay", "30")
                        .param("maxShiftsPerDay", "2").param("minRestHours", "11").param("maxConsecutiveDays", "5")
                        .param("deadlineDay", "WEDNESDAY").param("deadlineTime", "20:00")
                        .param("reminderHoursBefore", "tomorrow").param("hoursWarning", "18")
                        .param("availabilityWeeksAhead", "6")
                        .param("solverTimeLimitSeconds", "20").param("weightMinHoursShortfall", "10")
                        .param("weightFairnessDeviation", "2").param("weightPreferredSlot", "1")
                        .param("retentionDays", "365"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Use 1 to 16 hours.")))
                .andExpect(content().string(containsString("Use numbers separated by commas")));
    }
}
