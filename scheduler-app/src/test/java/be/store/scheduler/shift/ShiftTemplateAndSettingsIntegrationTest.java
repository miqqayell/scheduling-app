package be.store.scheduler.shift;

import be.store.scheduler.audit.AuditAction;
import be.store.scheduler.audit.AuditLogEntry;
import be.store.scheduler.audit.AuditLogRepository;
import be.store.scheduler.employee.SkillRepository;
import be.store.scheduler.rules.StoreSettingsRepository;
import be.store.scheduler.support.IntegrationTest;
import be.store.scheduler.support.Sessions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ShiftTemplateAndSettingsIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ShiftTemplateRepository templates;
    @Autowired
    SkillRepository skills;
    @Autowired
    StoreSettingsRepository settings;
    @Autowired
    AuditLogRepository auditLog;
    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    MockHttpSession admin;

    @BeforeEach
    void logIn() throws Exception {
        admin = Sessions.admin(mvc);
    }

    private String skillId(String code) {
        return String.valueOf(skills.findByCode(code).orElseThrow().getId());
    }

    private MockHttpServletRequestBuilder templateRequest(String url, String name) {
        return templateRequest(url, name, 2, 3, 1);
    }

    private MockHttpServletRequestBuilder templateRequest(String url, String name, int min, int max, int closers) {
        return post(url).session(admin).with(csrf())
                .param("name", name)
                .param("days", "MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY")
                .param("startTime", "17:00").param("endTime", "22:00")
                .param("minStaff", String.valueOf(min)).param("maxStaff", String.valueOf(max))
                .param("requirements[" + skillId("CLOSE") + "]", String.valueOf(closers))
                .param("requirements[" + skillId("CASH_COUNT") + "]", "1")
                .param("requirements[" + skillId("OPEN") + "]", "0");
    }

    private ShiftTemplate findByName(String name) {
        return templates.findAllByOrderByStartTimeAscNameAsc().stream()
                .filter(t -> t.getName().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void createListEditAndDeleteAShiftTemplate() throws Exception {
        String name = "Closing " + UUID.randomUUID().toString().substring(0, 4);
        mvc.perform(templateRequest("/admin/templates", name)).andExpect(redirectedUrl("/admin/templates"));

        ShiftTemplate created = findByName(name);
        assertThat(jdbc.queryForObject("select start_time::text || '-' || end_time::text from shift_template where id = ?",
                String.class, created.getId())).as("times are stored as typed, never shifted by a time zone")
                .isEqualTo("17:00:00-22:00:00");
        assertThat(settings.current().getStoreOpensAt()).isEqualTo(LocalTime.of(7, 0));
        assertThat(created.getDays()).containsExactly(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);
        assertThat(created.durationMinutes()).isEqualTo(300);

        mvc.perform(get("/admin/templates").session(admin))
                .andExpect(content().string(containsString(name)))
                .andExpect(content().string(containsString("Mon–Fri")))
                .andExpect(content().string(containsString("2–3 people")))
                .andExpect(content().string(containsString("1 × Close")))
                .andExpect(content().string(containsString("1 × Cash")))
                .andExpect(content().string(containsString("Rules the schedule must follow")));

        mvc.perform(post("/admin/templates/{id}", created.getId()).session(admin).with(csrf())
                        .param("name", name).param("days", "SATURDAY", "SUNDAY")
                        .param("startTime", "22:00").param("endTime", "02:00")
                        .param("minStaff", "1").param("maxStaff", "1"))
                .andExpect(redirectedUrl("/admin/templates"));
        mvc.perform(get("/admin/templates").session(admin))
                .andExpect(content().string(containsString("Sat, Sun")))
                .andExpect(content().string(containsString("(ends the next day)")));

        mvc.perform(post("/admin/templates/{id}/delete", created.getId()).session(admin).with(csrf()))
                .andExpect(redirectedUrl("/admin/templates"));
        assertThat(templates.findById(created.getId())).isEmpty();

        assertThat(auditLog.findByTargetTypeAndTargetIdOrderByIdAsc("SHIFT_TEMPLATE", created.getId().toString()))
                .extracting(AuditLogEntry::getAction)
                .containsExactly(AuditAction.SHIFT_TEMPLATE_ADDED, AuditAction.SHIFT_TEMPLATE_UPDATED,
                        AuditAction.SHIFT_TEMPLATE_DELETED);
    }

    @Test
    void invalidTemplatesAreRejectedWithClearMessages() throws Exception {
        mvc.perform(templateRequest("/admin/templates", "Broken", 3, 2, 1))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Max people can&#39;t be less than min people.")));

        mvc.perform(post("/admin/templates").session(admin).with(csrf())
                        .param("name", "No days").param("_days", "on").param("startTime", "09:00").param("endTime", "09:00")
                        .param("minStaff", "1").param("maxStaff", "1"))
                .andExpect(content().string(containsString("Pick at least one day.")))
                .andExpect(content().string(containsString("End time can&#39;t be the same as the start time.")));

        mvc.perform(templateRequest("/admin/templates", "Too many", 1, 2, 3))
                .andExpect(content().string(containsString("max people")));
    }

    @Test
    void settingsAreSavedAndOnlyChangesAreLogged() throws Exception {
        mvc.perform(get("/admin/settings").session(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"20\"")));

        mvc.perform(post("/admin/settings").session(admin).with(csrf())
                        .param("defaultMaxHoursPerWeek", "20").param("maxHoursPerDay", "8.5")
                        .param("maxShiftsPerDay", "2").param("minRestHours", "11").param("maxConsecutiveDays", "5")
                        .param("deadlineDay", "THURSDAY").param("deadlineTime", "18:00")
                        .param("reminderHoursBefore", "24, 48,24").param("hoursWarning", "18")
                        .param("storeOpensAt", "07:00").param("storeClosesAt", "22:00")
                        .param("solverTimeLimitSeconds", "20").param("weightMinHoursShortfall", "10")
                        .param("weightFairnessDeviation", "2").param("weightPreferredSlot", "1")
                        .param("retentionDays", "365"))
                .andExpect(redirectedUrl("/admin/settings"));

        var saved = settings.current();
        assertThat(saved.getMaxMinutesPerDay()).isEqualTo(510);
        assertThat(saved.getAvailabilityDeadlineDay()).isEqualTo(DayOfWeek.THURSDAY);
        assertThat(saved.getAvailabilityDeadlineTime()).isEqualTo(LocalTime.of(18, 0));
        assertThat(saved.reminderHours()).containsExactly(48, 24);

        AuditLogEntry entry = auditLog.findByActionOrderByIdAsc(AuditAction.SETTINGS_UPDATED).getLast();
        assertThat(entry.getAfterState()).contains("maxMinutesPerDay").contains("510").doesNotContain("retentionDays");

        mvc.perform(get("/admin/templates").session(admin))
                .andExpect(content().string(containsString("Thursday 18:00, the week before")))
                .andExpect(content().string(containsString("48 h + 24 h")));
    }

    @Test
    void invalidSettingsAreRejected() throws Exception {
        mvc.perform(post("/admin/settings").session(admin).with(csrf())
                        .param("defaultMaxHoursPerWeek", "20").param("maxHoursPerDay", "30")
                        .param("maxShiftsPerDay", "2").param("minRestHours", "11").param("maxConsecutiveDays", "5")
                        .param("deadlineDay", "WEDNESDAY").param("deadlineTime", "20:00")
                        .param("reminderHoursBefore", "tomorrow").param("hoursWarning", "18")
                        .param("storeOpensAt", "07:00").param("storeClosesAt", "22:00")
                        .param("solverTimeLimitSeconds", "20").param("weightMinHoursShortfall", "10")
                        .param("weightFairnessDeviation", "2").param("weightPreferredSlot", "1")
                        .param("retentionDays", "365"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Use 1 to 16 hours.")))
                .andExpect(content().string(containsString("Use numbers separated by commas")));
    }
}
