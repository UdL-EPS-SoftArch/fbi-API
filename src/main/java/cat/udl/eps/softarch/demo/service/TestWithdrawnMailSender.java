package cat.udl.eps.softarch.demo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** Tells the author that a custom test was withdrawn by moderation (US-EST-34), once the withdrawal is committed. */
@Component
public class TestWithdrawnMailSender {
    static final String SUBJECT = "Your test was withdrawn by moderation";

    private static final Logger LOG = LoggerFactory.getLogger(TestWithdrawnMailSender.class);
    private final JavaMailSender sender;
    private final String from;

    public TestWithdrawnMailSender(JavaMailSender sender, @Value("${email-verification.from}") String from) {
        this.sender = sender;
        this.from = from;
    }

    @Async
    @TransactionalEventListener
    public void send(TestWithdrawnMail event) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(event.email());
            message.setSubject(SUBJECT);
            message.setText("Your test \"" + event.title() + "\" was withdrawn by an administrator on "
                    + event.date() + ".\n\nReason: " + event.reason());
            sender.send(message);
        } catch (RuntimeException exception) {
            LOG.error("Unable to send the moderation withdrawal email", exception);
        }
    }
}
