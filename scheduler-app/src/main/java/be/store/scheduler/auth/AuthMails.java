package be.store.scheduler.auth;

import be.store.scheduler.common.AppProperties;
import be.store.scheduler.employee.Employee;
import be.store.scheduler.mail.MailService;
import be.store.scheduler.mail.OutgoingMail;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

@Component
public class AuthMails {

    private final MailService mailService;
    private final MessageSource messages;
    private final AppProperties properties;
    private final TokenService tokenService;

    public AuthMails(MailService mailService, MessageSource messages, AppProperties properties, TokenService tokenService) {
        this.mailService = mailService;
        this.messages = messages;
        this.properties = properties;
        this.tokenService = tokenService;
    }

    public void sendInvite(Employee employee, String rawToken) {
        send(employee, "mail.invite", properties.baseUrl() + "/invite/" + rawToken, TokenType.INVITE);
    }

    public void sendPasswordReset(Employee employee, String rawToken) {
        send(employee, "mail.reset", properties.baseUrl() + "/reset-password/" + rawToken, TokenType.PASSWORD_RESET);
    }

    private void send(Employee employee, String key, String link, TokenType type) {
        long hours = tokenService.validity(type).toHours();
        var locale = LocaleContextHolder.getLocale();
        String subject = messages.getMessage(key + ".subject", null, locale);
        String body = messages.getMessage(key + ".body", new Object[]{employee.getFirstName(), link, hours}, locale);
        mailService.send(new OutgoingMail(employee.getEmail(), subject, body));
    }
}
