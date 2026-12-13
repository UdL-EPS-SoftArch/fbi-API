package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.repository.NotificationRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;

@Service
public class NotificationCleanupService {
    private static final Duration RETENTION = Duration.ofDays(90);

    private final NotificationRepository notifications;
    private final Clock clock;

    public NotificationCleanupService(NotificationRepository notifications, Clock clock) {
        this.notifications = notifications;
        this.clock = clock;
    }

    @Scheduled(cron = "${NOTIFICATION_CLEANUP_CRON:0 30 3 * * *}", zone = "UTC")
    public void cleanupNotifications() {
        notifications.deleteExpired(clock.instant().minus(RETENTION));
    }
}
