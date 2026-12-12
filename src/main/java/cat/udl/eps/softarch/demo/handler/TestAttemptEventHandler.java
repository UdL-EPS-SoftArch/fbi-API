package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.config.QuestionTransactionFilter;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.service.BadgeService;
import cat.udl.eps.softarch.demo.service.LeaderboardService;
import cat.udl.eps.softarch.demo.service.TestAttemptService;
import org.springframework.data.rest.core.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

@Component
@RepositoryEventHandler
public class TestAttemptEventHandler {
    final TestAttemptRepository testAttemptRepository;
    final QuestionRepository questions;
    final TestRepository tests;
    final AnswerOptionRepository options;
    final TestAttemptService testAttemptService;
    final LeaderboardService leaderboardService;
    final BadgeService badgeService;

    public TestAttemptEventHandler(QuestionRepository questions, TestRepository tests, TestAttemptRepository testAttemptRepository,
                                   TestAttemptService testAttemptService, AnswerOptionRepository options,
                                   LeaderboardService leaderboardService,
                                   BadgeService badgeService) {
        this.questions = questions;
        this.options = options;
        this.tests = tests;
        this.testAttemptRepository = testAttemptRepository;
        this.testAttemptService = testAttemptService;
        this.leaderboardService = leaderboardService;
        this.badgeService = badgeService;
    }

    @HandleBeforeCreate
    public void handleTestAttemptPreCreate(TestAttempt attempt) {
        User user = CurrentUser.get();
        boolean admin = CurrentUser.isAdmin(user);

        attempt.setUser(user);
        attempt.setStatus(TestAttempt.Status.IN_PROGRESS);
        attempt.setStartedAt(Instant.now());
        attempt.setCountsForLeaderboard(false);
        // The client cannot choose the type: administrators validate, students take regular attempts
        attempt.setAttemptType(admin ? TestAttempt.AttemptType.VALIDATION : TestAttempt.AttemptType.REGULAR);

        Test test = attempt.getTest();
        if (test == null) {
            return; // Rejected by @NotNull validation
        }
        tests.lockForContentChange(test.getId()).orElseThrow();
        TestRepository.TestSnapshot storedTest = tests.findSnapshotById(test.getId()).orElseThrow();
        checkAvailable(storedTest, user, admin);
        attempt.setOfficialRetake(!admin && storedTest.getTestType() == Test.TestType.OFFICIAL
                && testAttemptRepository.hasOfficialSubmission(user.getId(), test.getId(), null));
        var testQuestions = questions.listByTestId(test.getId());
        testAttemptService.recordSnapshot(attempt, testQuestions);
        attempt.setQuestionIds(new java.util.ArrayList<>(testQuestions.stream().map(q -> q.getId()).toList()));
        attempt.setQuestionOrderRecorded(true);
        attempt.setAttemptNumber((int) testAttemptRepository.countByUserAndTest(user, test) + 1);
    }

    @HandleBeforeSave
    public void handleTestAttemptPreSave(TestAttempt attempt) {
        User user = CurrentUser.get();

        // The incoming entity is already merged with the request body: compare with the stored row
        TestAttemptRepository.AttemptSnapshot stored = testAttemptRepository.findSnapshotById(attempt.getId())
                .orElseThrow(() -> new AccessDeniedException("Attempt not found"));

        tests.lockForContentChange(stored.getTestId()).orElseThrow();
        stored = testAttemptRepository.findSnapshotById(attempt.getId())
                .orElseThrow(() -> new AccessDeniedException("Attempt not found"));

        // Only the user taking the test can touch the attempt (administrators included)
        if (!user.getUsername().equals(stored.getOwnerUsername())) {
            throw new AccessDeniedException("Only the user taking the test can modify the attempt");
        }
        var requestAttributes = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
        var request = requestAttributes.getRequest();
        if (stored.getStatus() == TestAttempt.Status.SUBMITTED
                && Boolean.TRUE.equals(request.getAttribute(QuestionTransactionFilter.SUBMISSION_RETRY))) {
            request.setAttribute(QuestionTransactionFilter.SUBMISSION_RETRY, "completed");
            return;
        }
        // Submitted and abandoned attempts are final
        if (stored.getStatus() != TestAttempt.Status.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A finished attempt cannot be modified");
        }
        // Identity of the attempt cannot be rewritten
        if (!stored.getOwnerUsername().equals(CurrentUser.usernameOf(attempt.getUser()))) {
            throw new AccessDeniedException("The user of an attempt cannot be changed");
        }
        if (attempt.getTest() == null || !stored.getTestId().equals(attempt.getTest().getId())) {
            throw new AccessDeniedException("The test of an attempt cannot be changed");
        }
        if (attempt.getAttemptType() != stored.getAttemptType()) {
            throw new AccessDeniedException("The type of an attempt cannot be changed");
        }

        // Allowed transitions from IN_PROGRESS: stay, SUBMITTED, ABANDONED
        if (attempt.getStatus() == TestAttempt.Status.SUBMITTED) {
            testAttemptService.submit(attempt); // grading, counters, countsForLeaderboard, submittedAt
        }
    }

    // A SUBMITTED attempt can no longer be modified, so reaching this point with SUBMITTED
    // means the attempt has just been submitted.
    @HandleAfterSave
    public void handleTestAttemptPostSave(TestAttempt attempt) {
        var request = ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes()).getRequest();
        if ("completed".equals(request.getAttribute(QuestionTransactionFilter.SUBMISSION_RETRY))
                || attempt.getStatus() != TestAttempt.Status.SUBMITTED
                || Boolean.TRUE.equals(attempt.getOfficialRetake())) {
            return;
        }
        if (Boolean.TRUE.equals(attempt.getCountsForLeaderboard())) {
            leaderboardService.recalculateAfterSubmission(attempt.getUser().getId());
        } else if (attempt.getAttemptType() == TestAttempt.AttemptType.REGULAR
                && attempt.getTest().getTestType() == Test.TestType.OFFICIAL) {
            badgeService.evaluate(List.of(attempt.getUser().getId()));
        }
    }

    @HandleBeforeLinkSave
    @HandleBeforeLinkDelete
    public void handleTestAttemptPreLinkChange(TestAttempt attempt, Object linked) {
        CurrentUser.denyRelationChange();
    }

    // Attempts are the history behind scores, rankings and badges (2.4.5): they are never
    // physically deleted, administrators included. An unfinished attempt can be ABANDONED instead.
    @HandleBeforeDelete
    public void handleTestAttemptPreDelete(TestAttempt attempt) {
        CurrentUser.get();
        throw new AccessDeniedException("Test attempts cannot be deleted");
    }

    private void checkAvailable(TestRepository.TestSnapshot test, User user, boolean admin) {
        boolean custom = test.getTestType() == Test.TestType.CUSTOM;
        if (admin && !custom) {
            return; // Administrators can validate official tests before publication.
        }
        boolean available = test.getStatus() == Test.Status.PUBLISHED
                && (custom || Boolean.TRUE.equals(test.getIsPublic()) || user.getUsername().equals(test.getAuthorUsername()));
        if (!available) {
            throw new AccessDeniedException("This test is not available");
        }
    }
}
