package be.store.scheduler.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "app.mail.mode", havingValue = "log")
public class LoggingMailService implements MailService {

    private static final Logger log = LoggerFactory.getLogger(LoggingMailService.class);

    @Override
    public void send(OutgoingMail mail) {
        log.info("""

                ---- mail (not sent, app.mail.mode=log) ----
                To: {}
                Subject: {}

                {}
                --------------------------------------------""", mail.to(), mail.subject(), mail.body());
    }
}
