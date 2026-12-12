package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Service
public class TestAttemptExpiryService {
    private static final Logger logger = LoggerFactory.getLogger(TestAttemptExpiryService.class);
    private static final Duration SUBMISSION_WINDOW = Duration.ofDays(7);

    private final TestAttemptRepository attempts;
    private final TestAttemptService submissions;
    private final Clock clock;

    public TestAttemptExpiryService(TestAttemptRepository attempts, TestAttemptService submissions, Clock clock) {
        this.attempts = attempts;
        this.submissions = submissions;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${ATTEMPT_EXPIRY_DELAY:PT1M}", initialDelayString = "${ATTEMPT_EXPIRY_DELAY:PT1M}")
    public void expireUnfinishedAttempts() {
        Instant cutoff = clock.instant().minus(SUBMISSION_WINDOW);
        for (var candidate : attempts.findExpiringAttempts(cutoff)) {
            try {
                submissions.submitExpiredAttempt(candidate, cutoff, clock);
            } catch (RuntimeException failure) {
                logger.warn("Could not submit expired test attempt {}", candidate.getId(), failure);
            }
        }
    }
}
