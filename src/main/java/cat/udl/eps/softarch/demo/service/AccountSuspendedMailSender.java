package cat.udl.eps.softarch.demo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class AccountSuspendedMailSender {
    private static final Logger LOG = LoggerFactory.getLogger(AccountSuspendedMailSender.class);
    private final JavaMailSender sender;
    private final String from;

    public AccountSuspendedMailSender(JavaMailSender sender, @Value("${email-verification.from}") String from) {
        this.sender = sender;
        this.from = from;
    }

    @Async
    @TransactionalEventListener
    public void send(AccountSuspendedMail event) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(event.email());
            message.setSubject("Your account has been suspended");
            message.setText("Your account has been suspended.\n\nReason: " + event.reason());
            sender.send(message);
        } catch (RuntimeException exception) {
            LOG.error("Unable to send account suspension email", exception);
        }
    }
}
