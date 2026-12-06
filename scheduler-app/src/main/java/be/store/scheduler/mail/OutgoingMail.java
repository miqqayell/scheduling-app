package be.store.scheduler.mail;

public record OutgoingMail(String to, String subject, String body) {
}
