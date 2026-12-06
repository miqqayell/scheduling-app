package be.store.scheduler.employee;

import be.store.scheduler.audit.AuditAction;
import be.store.scheduler.audit.AuditLogEntry;
import be.store.scheduler.audit.AuditLogRepository;
import be.store.scheduler.support.CapturingMailService;
import be.store.scheduler.support.IntegrationTest;
import be.store.scheduler.support.Sessions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.UUID;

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
class EmployeeAdminIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    EmployeeRepository employees;
    @Autowired
    SkillRepository skills;
    @Autowired
    AuditLogRepository auditLog;
    @Autowired
    CapturingMailService mails;

    MockHttpSession admin;

    @BeforeEach
    void logIn() throws Exception {
        admin = Sessions.admin(mvc);
    }

    private static String uniqueEmail(String name) {
        return name + "-" + UUID.randomUUID().toString().substring(0, 8) + "@store.test";
    }

    private long skillId(String code) {
        return skills.findByCode(code).orElseThrow().getId();
    }

    private MockHttpServletRequestBuilder createRequest(String firstName, String email) {
        return post("/admin/employees").session(admin).with(csrf())
                .param("firstName", firstName)
                .param("lastName", "Vermeulen")
                .param("email", email)
                .param("role", "STUDENT")
                .param("skillIds", String.valueOf(skillId("BAKERY")))
                .param("maxHoursPerWeek", "20");
    }

    private Employee create(String firstName) throws Exception {
        String email = uniqueEmail(firstName.toLowerCase());
        mvc.perform(createRequest(firstName, email)).andExpect(redirectedUrl("/admin/employees"));
        return employees.findByEmailIgnoreCase(email).orElseThrow();
    }

    @Test
    void addingAnEmployeeSendsTheInviteAndListsThem() throws Exception {
        String email = uniqueEmail("lotte");
        mvc.perform(createRequest("Lotte", email))
                .andExpect(redirectedUrl("/admin/employees"))
                .andExpect(flash().attribute("flashKey", "employee.flash.invited"));

        Employee lotte = employees.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(lotte.getMaxMinutesPerWeek()).as("20 h is the store default, so no override").isNull();
        assertThat(mails.lastLinkTo(email, "/invite/")).isPresent();

        mvc.perform(get("/admin/employees").session(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Lotte Vermeulen")))
                .andExpect(content().string(containsString("Invite sent")))
                .andExpect(content().string(containsString("Bakery")));
    }

    @Test
    void invalidOrDuplicateInputIsShownNextToTheField() throws Exception {
        mvc.perform(post("/admin/employees").session(admin).with(csrf())
                        .param("firstName", "").param("lastName", "X").param("email", "not-an-email")
                        .param("role", "STUDENT").param("maxHoursPerWeek", "20"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("This field is required.")))
                .andExpect(content().string(containsString("Enter a valid email address.")));

        Employee existing = create("Dana");
        mvc.perform(createRequest("Other", existing.getEmail().toUpperCase()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Someone with this email already exists.")));

        mvc.perform(createRequest("Min", uniqueEmail("min")).param("minHoursPerWeek", "25"))
                .andExpect(content().string(containsString("The minimum can&#39;t be more than the maximum.")));
    }

    @Test
    void editingSavesSkillsHoursAndWritesTheChangeLog() throws Exception {
        Employee ali = create("Ali");

        mvc.perform(post("/admin/employees/{id}", ali.getId()).session(admin).with(csrf())
                        .param("firstName", "Ali").param("lastName", "Vermeulen").param("email", ali.getEmail())
                        .param("role", "SENIOR_STUDENT")
                        .param("skillIds", String.valueOf(skillId("CLOSE")), String.valueOf(skillId("CASH_COUNT")))
                        .param("maxHoursPerWeek", "24").param("minHoursPerWeek", "12").param("coreStaff", "true"))
                .andExpect(redirectedUrl("/admin/employees"));

        Employee saved = employees.findAllForOverview().stream().filter(e -> e.getId().equals(ali.getId())).findFirst().orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.SENIOR_STUDENT);
        assertThat(saved.getSkills()).extracting(Skill::getCode).containsExactlyInAnyOrder("CLOSE", "CASH_COUNT");
        assertThat(saved.getMaxMinutesPerWeek()).isEqualTo(24 * 60);
        assertThat(saved.getMinMinutesPerWeek()).isEqualTo(12 * 60);
        assertThat(saved.isCoreStaff()).isTrue();

        List<AuditLogEntry> log = auditLog.findByTargetTypeAndTargetIdOrderByIdAsc("EMPLOYEE", ali.getId().toString());
        AuditLogEntry update = log.getLast();
        assertThat(update.getAction()).isEqualTo(AuditAction.EMPLOYEE_UPDATED);
        assertThat(update.getActorName()).isEqualTo("Store M.");
        assertThat(update.getBeforeState()).contains("\"STUDENT\"").contains("BAKERY");
        assertThat(update.getAfterState()).contains("SENIOR_STUDENT").contains("CASH_COUNT").contains("1440");
    }

    @Test
    void deactivateAndReactivate() throws Exception {
        Employee sam = create("Sam");

        mvc.perform(post("/admin/employees/{id}/deactivate", sam.getId()).session(admin).with(csrf()))
                .andExpect(flash().attribute("flashKey", "employee.flash.deactivated"));
        assertThat(employees.findById(sam.getId()).orElseThrow().status()).isEqualTo(EmployeeStatus.DEACTIVATED);

        mvc.perform(post("/admin/employees/{id}/reactivate", sam.getId()).session(admin).with(csrf()))
                .andExpect(flash().attribute("flashKey", "employee.flash.reactivated"));
        assertThat(employees.findById(sam.getId()).orElseThrow().status()).isEqualTo(EmployeeStatus.INVITE_SENT);
    }

    @Test
    void managerCannotDeactivateOrDemoteThemself() throws Exception {
        Employee me = employees.findByEmailIgnoreCase(IntegrationTest.ADMIN_EMAIL).orElseThrow();

        mvc.perform(post("/admin/employees/{id}/deactivate", me.getId()).session(admin).with(csrf()))
                .andExpect(flash().attribute("flashKey", "employee.error.deactivateSelf"));

        mvc.perform(post("/admin/employees/{id}", me.getId()).session(admin).with(csrf())
                        .param("firstName", "Store").param("lastName", "Manager").param("email", me.getEmail())
                        .param("role", "STUDENT").param("maxHoursPerWeek", "20"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("remove the manager role from your own account")));
        assertThat(employees.findById(me.getId()).orElseThrow().getRole()).isEqualTo(Role.ADMIN);
    }

    @Test
    void resendInviteAndPasswordLink() throws Exception {
        Employee noor = create("Noor");
        String first = mails.lastLinkTo(noor.getEmail(), "/invite/").orElseThrow();

        mvc.perform(post("/admin/employees/{id}/resend-invite", noor.getId()).session(admin).with(csrf()))
                .andExpect(flash().attribute("flashKey", "employee.flash.inviteResent"));
        assertThat(mails.lastLinkTo(noor.getEmail(), "/invite/")).isPresent().get().isNotEqualTo(first);

        mvc.perform(get("/invite/{token}", first)).andExpect(content().string(containsString("work anymore")));
    }

    @Test
    void addingASkillMakesItAvailableEverywhere() throws Exception {
        String label = "Fresh delivery " + UUID.randomUUID().toString().substring(0, 4);
        mvc.perform(post("/admin/skills").session(admin).with(csrf())
                        .param("label", label).param("shortLabel", "Fresh").param("letter", "f"))
                .andExpect(flash().attribute("flashKey", "skill.flash.added"));

        Skill skill = skills.findByCode(SkillService.toCode(label)).orElseThrow();
        assertThat(skill.getCode()).startsWith("FRESH_DELIVERY_");
        assertThat(skill.getLetter()).isEqualTo("F");

        mvc.perform(post("/admin/skills").session(admin).with(csrf()).param("label", label))
                .andExpect(flash().attribute("flashKey", "skill.error.duplicate"));
    }

    @Test
    void studentsCannotManageEmployeesOrSettings() throws Exception {
        Employee student = create("Jonas");
        mvc.perform(post("/invite/{token}", mails.lastLinkTo(student.getEmail(), "/invite/").orElseThrow()).with(csrf())
                        .param("password", "jonas-password-1").param("repeatPassword", "jonas-password-1")
                        .param("privacyAccepted", "true"))
                .andExpect(redirectedUrl("/login?activated"));
        MockHttpSession session = Sessions.logIn(mvc, student.getEmail(), "jonas-password-1");

        mvc.perform(createRequest("Hacker", uniqueEmail("hacker")).session(session)).andExpect(status().isForbidden());
        mvc.perform(post("/admin/settings").session(session).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/admin/templates").session(session).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/admin/employees/{id}/deactivate", student.getId()).session(session).with(csrf()))
                .andExpect(status().isForbidden());
    }
}
