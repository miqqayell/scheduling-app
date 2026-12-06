package be.store.scheduler.support;

import be.store.scheduler.mail.MailService;
import be.store.scheduler.mail.OutgoingMail;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CapturingMailService implements MailService {

    private final List<OutgoingMail> sent = new CopyOnWriteArrayList<>();

    @Override
    public void send(OutgoingMail mail) {
        sent.add(mail);
    }

    public List<OutgoingMail> sentTo(String email) {
        return sent.stream().filter(m -> m.to().equalsIgnoreCase(email)).toList();
    }

    public Optional<String> lastLinkTo(String email, String path) {
        List<OutgoingMail> mails = sentTo(email);
        if (mails.isEmpty()) {
            return Optional.empty();
        }
        Matcher matcher = Pattern.compile(Pattern.quote(path) + "([A-Za-z0-9_-]+)").matcher(mails.getLast().body());
        return matcher.find() ? Optional.of(matcher.group(1)) : Optional.empty();
    }
}
