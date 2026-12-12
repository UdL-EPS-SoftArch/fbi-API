package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Badge;
import cat.udl.eps.softarch.demo.domain.Notification;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.domain.UserBadge;
import cat.udl.eps.softarch.demo.repository.BadgeRepository;
import cat.udl.eps.softarch.demo.repository.NotificationRepository;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.UserBadgeRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Awards badges automatically after official grading and leaderboard updates.
 */
@Service
public class BadgeService {

    /**
     * Requirement types the system knows how to measure. They are PROPOSED values: the
     * requirements document says they still need team approval. Badge.requirementType must
     * match one of these names; any other value is ignored (never awarded).
     */
    public enum RequirementType {
        /** Number of different official tests completed. */
        OFFICIAL_TESTS_COMPLETED,
        /** Number of official tests with a perfect first submission (every question correct). */
        PERFECT_SCORES,
        /** Sum of first submission scores for official tests. */
        OFFICIAL_SCORE_TOTAL
    }

    private final BadgeRepository badgeRepository;
    private final UserBadgeRepository userBadgeRepository;
    private final TestAttemptRepository testAttemptRepository;
    private final UserRepository users;
    private final NotificationRepository notifications;

    public BadgeService(BadgeRepository badgeRepository,
                        UserBadgeRepository userBadgeRepository,
                        TestAttemptRepository testAttemptRepository,
                        UserRepository users, NotificationRepository notifications) {
        this.badgeRepository = badgeRepository;
        this.userBadgeRepository = userBadgeRepository;
        this.testAttemptRepository = testAttemptRepository;
        this.users = users;
        this.notifications = notifications;
    }

    @Transactional
    public void evaluate(Collection<Long> candidateIds) {
        if (candidateIds.isEmpty()) {
            return;
        }
        List<Badge> activeBadges = badgeRepository.listActiveForEvaluation();
        if (activeBadges.isEmpty()) {
            return;
        }

        // Lock each student before reading their awards. Use the same order across batches.
        candidateIds.stream().distinct().sorted().forEach(id -> users.findStudentForBadgeEvaluation(id)
                .ifPresent(student -> evaluateStudent(student, activeBadges)));
    }

    private void evaluateStudent(User user, List<Badge> activeBadges) {
        Set<Long> owned = new HashSet<>(userBadgeRepository.findOwnedBadgeIds(user.getId()));
        RequirementMetrics metrics = measureRequirements(user.getId());
        for (Badge badge : activeBadges) {
            Long measured = metrics.progressFor(badge);
            if (measured != null && measured >= badge.getRequirementValue() && !owned.contains(badge.getId())) {
                award(user, badge);
            }
        }
    }

    public RequirementMetrics measureRequirements(Long userId) {
        Set<Long> completedTests = new HashSet<>();
        Set<Long> perfectTests = new HashSet<>();
        Map<Long, Integer> bestByTest = new HashMap<>();
        for (TestAttempt attempt : testAttemptRepository.listSubmittedOfficialByUserId(userId)) {
            Long testId = attempt.getTest().getId();
            completedTests.add(testId);
            if (attempt.getCorrectCount() != null && attempt.getCorrectCount() > 0
                    && isZero(attempt.getIncorrectCount()) && isZero(attempt.getUnansweredCount())) {
                perfectTests.add(testId);
            }
            bestByTest.merge(testId, attempt.getScore() == null ? 0 : attempt.getScore(), Math::max);
        }
        long scoreTotal = bestByTest.values().stream().mapToLong(Integer::longValue).sum();
        return new RequirementMetrics(completedTests.size(), perfectTests.size(), scoreTotal);
    }

    public record RequirementMetrics(long completedTests, long perfectTests, long scoreTotal) {
        public Long progressFor(Badge badge) {
            RequirementType type = parse(badge.getRequirementType());
            if (type == null || badge.getRequirementValue() == null) {
                return null;
            }
            return switch (type) {
                case OFFICIAL_TESTS_COMPLETED -> completedTests;
                case PERFECT_SCORES -> perfectTests;
                case OFFICIAL_SCORE_TOTAL -> scoreTotal;
            };
        }
    }

    private void award(User user, Badge badge) {
        UserBadge userBadge = new UserBadge();
        userBadge.setUser(user);
        userBadge.setBadge(badge);
        userBadge.setEarnedAt(Instant.now());
        userBadge.setIsVisible(true);
        userBadgeRepository.save(userBadge);

        Notification notification = new Notification();
        notification.setRecipient(user);
        notification.setMessage("You earned the badge: " + badge.getName());
        notifications.save(notification);
    }

    private static boolean isZero(Integer value) {
        return value == null || value == 0;
    }

    private static RequirementType parse(String value) {
        if (value == null) {
            return null;
        }
        try {
            return RequirementType.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }
}
