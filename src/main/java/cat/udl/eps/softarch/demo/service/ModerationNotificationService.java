package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Notification;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.NotificationRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;

/**
 * Tells the author of a custom test that an administrator has withdrawn it for moderation
 * (US-EST-34): an in-app notification and an email with the title, the reason and the date.
 * It runs in the transaction of the withdrawal, and the email goes out once it has committed.
 */
@Service
public class ModerationNotificationService {
    private static final int MAX_MESSAGE_LENGTH = 1000;

    private final NotificationRepository notifications;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public ModerationNotificationService(NotificationRepository notifications, ApplicationEventPublisher events,
                                         Clock clock) {
        this.notifications = notifications;
        this.events = events;
        this.clock = clock;
    }

    public void notifyAuthor(Test test, User administrator) {
        User author = test.getAuthor();
        // Nobody to tell if the account no longer exists or is suspended (US-ADM-32), or if the author is the
        // one withdrawing it; the reason stays stored with the test either way
        if (author == null || author.isSuspended() || author.getId().equals(administrator.getId())) {
            return;
        }
        LocalDate date = LocalDate.now(clock);
        String reason = test.getModerationReason();
        String message = "Your test \"" + test.getTitle() + "\" was withdrawn by moderation on " + date
                + ". Reason: " + reason;

        Notification notification = new Notification();
        notification.setRecipient(author);
        notification.setMessage(message.length() <= MAX_MESSAGE_LENGTH ? message
                : message.substring(0, MAX_MESSAGE_LENGTH - 3) + "...");
        notifications.save(notification);
        events.publishEvent(new TestWithdrawnMail(author.getEmail(), test.getTitle(), reason, date));
    }
}
