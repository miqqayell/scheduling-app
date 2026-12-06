package be.store.scheduler.auth;

import be.store.scheduler.audit.AuditAction;
import be.store.scheduler.audit.AuditLogRepository;
import be.store.scheduler.employee.Employee;
import be.store.scheduler.employee.EmployeeRepository;
import be.store.scheduler.employee.EmployeeService;
import be.store.scheduler.employee.NewEmployee;
import be.store.scheduler.employee.Role;
import be.store.scheduler.support.CapturingMailService;
import be.store.scheduler.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class AuthFlowIntegrationTest {

    private static final String PASSWORD = "student-password-1";

    @Autowired
    MockMvc mvc;
    @Autowired
    InviteService inviteService;
    @Autowired
    EmployeeService employeeService;
    @Autowired
    EmployeeRepository employees;
    @Autowired
    AuditLogRepository auditLog;
    @Autowired
    CapturingMailService mails;
    @Autowired
    JdbcTemplate jdbc;

    private static String uniqueEmail(String name) {
        return name + "-" + UUID.randomUUID().toString().substring(0, 8) + "@store.test";
    }

    private String invite(String firstName, String email, Role role) {
        inviteService.invite(new NewEmployee(firstName, "Tester", email, role, Set.of("BAKERY"), null));
        return mails.lastLinkTo(email, "/invite/").orElseThrow();
    }

    private void acceptInvite(String token) throws Exception {
        mvc.perform(post("/invite/{token}", token).with(csrf())
                        .param("password", PASSWORD)
                        .param("repeatPassword", PASSWORD)
                        .param("privacyAccepted", "true"))
                .andExpect(redirectedUrl("/login?activated"));
    }

    private MockHttpSession logIn(String email, String password) throws Exception {
        MvcResult result = mvc.perform(formLogin("/login").userParameter("email").user(email).password(password))
                .andExpect(authenticated())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private MockHttpSession newStudentSession() throws Exception {
        String email = uniqueEmail("student");
        acceptInvite(invite("Sam", email, Role.STUDENT));
        return logIn(email, PASSWORD);
    }

    @Test
    void anonymousVisitorsAreSentToTheLoginPage() throws Exception {
        mvc.perform(get("/admin")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/availability")).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/login")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Invite only. No sign-up.")));
    }

    @Test
    void seededAdminConfirmsPrivacyNoteOnceAndLandsOnOverview() throws Exception {
        MockHttpSession session = logIn(IntegrationTest.ADMIN_EMAIL, IntegrationTest.ADMIN_PASSWORD);

        mvc.perform(get("/").session(session)).andExpect(redirectedUrl("/privacy?first"));
        mvc.perform(post("/privacy/accept").session(session).with(csrf())).andExpect(redirectedUrl("/"));
        mvc.perform(get("/").session(session)).andExpect(redirectedUrl("/admin"));
        mvc.perform(get("/admin").session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Week planning")));
    }

    @Test
    void wrongPasswordIsRejectedWithoutSayingWhy() throws Exception {
        mvc.perform(formLogin("/login").userParameter("email").user(IntegrationTest.ADMIN_EMAIL).password("wrong-password"))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?error"));
        mvc.perform(formLogin("/login").userParameter("email").user("nobody@store.test").password("whatever-123"))
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void studentCannotOpenAdminPages() throws Exception {
        MockHttpSession session = newStudentSession();

        mvc.perform(get("/admin").session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/admin/employees").session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/").session(session)).andExpect(redirectedUrl("/availability"));
        mvc.perform(get("/availability").session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Hi, Sam")));
    }

    @Test
    void inviteLinkSetsPasswordOnceAndIsStoredHashed() throws Exception {
        String email = uniqueEmail("lotte");
        String token = invite("Lotte", email, Role.STUDENT);

        assertThat(mails.sentTo(email).getLast().subject()).isEqualTo("You're invited to the store schedule");
        assertThat(jdbc.queryForObject("select count(*) from auth_token where token_hash = ?", Integer.class, token))
                .isZero();
        mvc.perform(formLogin("/login").userParameter("email").user(email).password(""))
                .andExpect(unauthenticated());

        mvc.perform(get("/invite/{token}", token)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Welcome, Lotte")))
                .andExpect(content().string(containsString(email)));

        mvc.perform(post("/invite/{token}", token).with(csrf())
                        .param("password", PASSWORD).param("repeatPassword", "something-else-1")
                        .param("privacyAccepted", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The passwords are not the same.")));
        mvc.perform(post("/invite/{token}", token).with(csrf())
                        .param("password", PASSWORD).param("repeatPassword", PASSWORD))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Please confirm you read the privacy note.")));
        mvc.perform(post("/invite/{token}", token).with(csrf())
                        .param("password", "short").param("repeatPassword", "short").param("privacyAccepted", "true"))
                .andExpect(content().string(containsString("Use 10 to 72 characters.")));

        acceptInvite(token);

        Employee saved = employees.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(saved.getPasswordHash()).isNotEqualTo(PASSWORD).startsWith("$2");
        assertThat(saved.getPrivacyAcceptedAt()).isNotNull();
        assertThat(auditLog.findByTargetTypeAndTargetIdOrderByIdAsc("EMPLOYEE", saved.getId().toString()))
                .extracting(e -> e.getAction())
                .containsExactly(AuditAction.EMPLOYEE_INVITED, AuditAction.INVITE_ACCEPTED);

        logIn(email, PASSWORD);
        mvc.perform(get("/invite/{token}", token))
                .andExpect(content().string(containsString("work anymore")));
    }

    @Test
    void expiredInviteIsRejectedAndCanBeResent() throws Exception {
        String email = uniqueEmail("late");
        String oldToken = invite("Late", email, Role.STUDENT);
        jdbc.update("update auth_token set expires_at = now() - interval '1 minute' where employee_id = "
                + "(select id from employee where email = ?)", email);

        mvc.perform(get("/invite/{token}", oldToken))
                .andExpect(content().string(containsString("work anymore")));

        inviteService.resendInvite(employees.findByEmailIgnoreCase(email).orElseThrow().getId());
        String newToken = mails.lastLinkTo(email, "/invite/").orElseThrow();
        assertThat(newToken).isNotEqualTo(oldToken);
        acceptInvite(newToken);
    }

    @Test
    void forgotPasswordDoesNotRevealWhetherAnAccountExists() throws Exception {
        String unknown = uniqueEmail("ghost");
        mvc.perform(post("/forgot-password").with(csrf()).param("email", unknown))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("If this email belongs to an account")));
        assertThat(mails.sentTo(unknown)).isEmpty();
    }

    @Test
    void passwordResetLinkChangesPasswordOnceAndLogsOutOtherSessions() throws Exception {
        String email = uniqueEmail("anna");
        acceptInvite(invite("Anna", email, Role.SENIOR_STUDENT));
        MockHttpSession oldSession = logIn(email, PASSWORD);

        mvc.perform(post("/forgot-password").with(csrf()).param("email", email.toUpperCase()))
                .andExpect(content().string(containsString("If this email belongs to an account")));
        String token = mails.lastLinkTo(email, "/reset-password/").orElseThrow();

        mvc.perform(get("/reset-password/{token}", token)).andExpect(status().isOk());
        mvc.perform(post("/reset-password/{token}", token).with(csrf())
                        .param("password", "brand-new-password").param("repeatPassword", "brand-new-password"))
                .andExpect(redirectedUrl("/login?reset"));

        mvc.perform(get("/availability").session(oldSession)).andExpect(redirectedUrl("/login?expired"));
        mvc.perform(formLogin("/login").userParameter("email").user(email).password(PASSWORD))
                .andExpect(unauthenticated());
        logIn(email, "brand-new-password");
        mvc.perform(get("/reset-password/{token}", token))
                .andExpect(content().string(containsString("work anymore")));
    }

    @Test
    void deactivatedEmployeeIsLoggedOutAndCannotLogInAgain() throws Exception {
        String email = uniqueEmail("ruben");
        acceptInvite(invite("Ruben", email, Role.STUDENT));
        MockHttpSession session = logIn(email, PASSWORD);
        mvc.perform(get("/availability").session(session)).andExpect(status().isOk());

        employeeService.deactivate(employees.findByEmailIgnoreCase(email).orElseThrow().getId());

        mvc.perform(get("/availability").session(session)).andExpect(redirectedUrl("/login?expired"));
        mvc.perform(formLogin("/login").userParameter("email").user(email).password(PASSWORD))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void formsWithoutCsrfTokenAreRejected() throws Exception {
        mvc.perform(post("/forgot-password").param("email", "a@b.test")).andExpect(status().isForbidden());
    }

    @Test
    void pagesSendSecurityHeaders() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(result -> assertThat(result.getResponse().getHeader("Content-Security-Policy"))
                        .contains("default-src 'self'"))
                .andExpect(result -> assertThat(result.getResponse().getHeader("Referrer-Policy"))
                        .isEqualTo("no-referrer"))
                .andExpect(content().string(not(containsString("cdn."))));
    }
}
