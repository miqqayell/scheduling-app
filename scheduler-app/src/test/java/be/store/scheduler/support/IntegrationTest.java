package be.store.scheduler.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = {
        "app.mail.mode=test",
        "app.base-url=http://localhost",
        "app.admin.email=" + IntegrationTest.ADMIN_EMAIL,
        "app.admin.password=" + IntegrationTest.ADMIN_PASSWORD
})
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, IntegrationTest.MailConfig.class})
public @interface IntegrationTest {

    String ADMIN_EMAIL = "manager@store.test";
    String ADMIN_PASSWORD = "manager-password-1";

    @TestConfiguration(proxyBeanMethods = false)
    class MailConfig {

        @Bean
        CapturingMailService capturingMailService() {
            return new CapturingMailService();
        }

        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock(java.time.ZoneId.of(be.store.scheduler.SchedulerApplication.TIME_ZONE));
        }
    }
}
