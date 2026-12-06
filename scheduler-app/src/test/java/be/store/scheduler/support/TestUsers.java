package be.store.scheduler.support;

import be.store.scheduler.auth.InviteService;
import be.store.scheduler.employee.Employee;
import be.store.scheduler.employee.NewEmployee;
import be.store.scheduler.employee.Role;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Set;
import java.util.UUID;

public final class TestUsers {

    public static final String PASSWORD = "student-password-1";

    private TestUsers() {
    }

    public record LoggedIn(Employee employee, MockHttpSession session) {
    }

    public static Employee create(InviteService invites, CapturingMailService mails, String firstName, Role role,
                                  Set<String> skills) {
        String email = firstName.toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8) + "@store.test";
        invites.invite(new NewEmployee(firstName, "Tester", email, role, skills, null));
        String token = mails.lastLinkTo(email, "/invite/").orElseThrow();
        return invites.accept(token, PASSWORD);
    }

    public static LoggedIn student(MockMvc mvc, InviteService invites, CapturingMailService mails, String firstName,
                                   Set<String> skills) throws Exception {
        Employee employee = create(invites, mails, firstName, Role.STUDENT, skills);
        return new LoggedIn(employee, Sessions.logIn(mvc, employee.getEmail(), PASSWORD));
    }
}
