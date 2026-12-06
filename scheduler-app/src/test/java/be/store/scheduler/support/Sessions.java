package be.store.scheduler.support;

import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;

public final class Sessions {

    private Sessions() {
    }

    public static MockHttpSession logIn(MockMvc mvc, String email, String password) throws Exception {
        MvcResult result = mvc.perform(formLogin("/login").userParameter("email").user(email).password(password))
                .andExpect(authenticated())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    public static MockHttpSession admin(MockMvc mvc) throws Exception {
        return logIn(mvc, IntegrationTest.ADMIN_EMAIL, IntegrationTest.ADMIN_PASSWORD);
    }
}
