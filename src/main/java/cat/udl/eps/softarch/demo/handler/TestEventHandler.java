package cat.udl.eps.softarch.demo.handler;

import java.time.Instant;
import java.util.Objects;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.data.rest.core.annotation.HandleAfterSave;
import org.springframework.data.rest.core.annotation.HandleBeforeCreate;
import org.springframework.data.rest.core.annotation.HandleBeforeDelete;
import org.springframework.data.rest.core.annotation.HandleBeforeLinkDelete;
import org.springframework.data.rest.core.annotation.HandleBeforeLinkSave;
import org.springframework.data.rest.core.annotation.HandleBeforeSave;
import org.springframework.data.rest.core.annotation.RepositoryEventHandler;
import org.springframework.data.rest.core.RepositoryConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.validation.Validator;
import org.springframework.web.server.ResponseStatusException;

import cat.udl.eps.softarch.demo.config.QuestionTransactionFilter;
import cat.udl.eps.softarch.demo.domain.AuditEntry.Action;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.AnswerAttemptRepository;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.repository.QuestionReorderRepository;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
import cat.udl.eps.softarch.demo.repository.ReportRepository;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.service.AdministrativeAccessDeniedException;
import cat.udl.eps.softarch.demo.service.AuditLogService;
import cat.udl.eps.softarch.demo.service.LeaderboardService;
import cat.udl.eps.softarch.demo.service.ModerationNotificationService;
import cat.udl.eps.softarch.demo.service.ModerationReportService;
import cat.udl.eps.softarch.demo.service.OfficialTestEditService;
import cat.udl.eps.softarch.demo.service.TestContentService;

@Component
@RepositoryEventHandler
public class TestEventHandler {
    final TestRepository testRepository;
    final LeaderboardService leaderboardService;
    final TestContentService testContentService;
    final Validator validator;
    final TestAttemptRepository testAttemptRepository;
    final AnswerAttemptRepository answerAttemptRepository;
    final ReportRepository reportRepository;
    final QuestionRepository questionRepository;
    final AnswerOptionRepository answerOptionRepository;
    final QuestionReorderRepository questionReorderRepository;
    final HttpServletRequest request; // proxy of the current request
    private final AuditLogService audit;
    private final ModerationNotificationService moderationNotifications;
    private final ModerationReportService moderationReports;
    private final OfficialTestEditService officialEdits;

    public TestEventHandler(TestRepository testRepository, LeaderboardService leaderboardService,
                            TestContentService testContentService, Validator validator,
                            TestAttemptRepository testAttemptRepository, AnswerAttemptRepository answerAttemptRepository,
                            ReportRepository reportRepository,
                            QuestionRepository questionRepository, AnswerOptionRepository answerOptionRepository,
                            QuestionReorderRepository questionReorderRepository, HttpServletRequest request,
                            AuditLogService audit, ModerationNotificationService moderationNotifications,
                            ModerationReportService moderationReports, OfficialTestEditService officialEdits) {

        this.testRepository = testRepository;
        this.leaderboardService = leaderboardService;
        this.testContentService = testContentService;
        this.validator = validator;
        this.testAttemptRepository = testAttemptRepository;
        this.answerAttemptRepository = answerAttemptRepository;
        this.reportRepository = reportRepository;
        this.questionRepository = questionRepository;
        this.answerOptionRepository = answerOptionRepository;
        this.questionReorderRepository = questionReorderRepository;
        this.request = request;
        this.audit = audit;
        this.moderationNotifications = moderationNotifications;
        this.moderationReports = moderationReports;
        this.officialEdits = officialEdits;
    }

    @HandleBeforeCreate
    public void handleTestPreCreate(Test test) {
        User user = CurrentUser.get();
        test.setAuthor(user);
        checkOfficialByAdmin(test.getTestType(), user);
        // Official tests are based on exams or official material of a given year (US-ADM-08)
        if (test.getTestType() == Test.TestType.OFFICIAL && test.getYear() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An official test needs a year");
        }
        if (isWithdrawnCustomTest(test.getTestType(), test.getStatus())) {
            requireModerationReason(test, CurrentUser.isAdmin(user));
        } else {
            test.setModerationReason(null);
        }
        // An archived subject keeps its tests, but no new ones can be added to it
        if (test.getSubject() != null && !test.getSubject().isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tests cannot be created in an archived subject");
        }
        // A new test has no questions yet, so it can only be published once they are added
        if (test.getStatus() == Test.Status.PUBLISHED) {
            testContentService.checkPublishable(test);
            validatePublishedTest(test);
        }
        setPublishedAt(test);
    }

    private boolean reviewedContentChanged(Test test, Test stored) {
        return !Objects.equals(stored.getTitle(), test.getTitle())
                || !Objects.equals(stored.getDescription(), test.getDescription())
                || !Objects.equals(stored.getYear(), test.getYear())
                || !Objects.equals(stored.getSource(), test.getSource())
                || !Objects.equals(stored.getTags(), test.getTags())
                || !Objects.equals(stored.getDifficulty(), test.getDifficulty())
                || stored.getTestType() != test.getTestType()
                || !Objects.equals(CurrentUser.usernameOf(stored.getAuthor()), CurrentUser.usernameOf(test.getAuthor()))
                || !Objects.equals(stored.getSubject() == null ? null : stored.getSubject().getId(),
                                   test.getSubject() == null ? null : test.getSubject().getId());
    }

    @HandleBeforeSave
    public void handleTestPreSave(Test test) {
        User user = CurrentUser.get();
        boolean admin = CurrentUser.isAdmin(user);

        // The incoming entity is already merged with the request body: the ownership and the
        // lifecycle rules are checked against what is stored in the database.
        TestRepository.TestSnapshot stored = testRepository.findSnapshotById(test.getId())
                .orElseThrow(() -> new AccessDeniedException("Test not found"));

        checkOfficialByAdmin(stored.getTestType(), user);
        checkOfficialByAdmin(test.getTestType(), user);
        boolean author = user.getUsername().equals(stored.getAuthorUsername());
        if (!admin) {
            if (isWithdrawnCustomTest(test.getTestType(), test.getStatus())
                    && stored.getStatus() != Test.Status.WITHDRAWN) {
                requireModerationReason(test, false);
            }
            if (!author) {
                throw new AccessDeniedException("Only the author can modify the test");
            }
            if (!user.getUsername().equals(CurrentUser.usernameOf(test.getAuthor()))) {
                throw new AccessDeniedException("The author of a test cannot be changed");
            }
        }
        boolean officialChange = stored.getTestType() == Test.TestType.OFFICIAL
                || test.getTestType() == Test.TestType.OFFICIAL;
        if (stored.getTestType() == Test.TestType.OFFICIAL
                && stored.getStatus() != Test.Status.DRAFT && test.getStatus() == Test.Status.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An official test cannot return to draft");
        }
        checkCustomTestStatus(test, stored, author, admin);
        checkTypeChange(test, stored);
        checkSubjectChange(test, stored);
        if (test.getStatus() == Test.Status.WITHDRAWN && stored.getStatus() != Test.Status.WITHDRAWN) {
            if (stored.getTestType() == Test.TestType.OFFICIAL && stored.getStatus() != Test.Status.PUBLISHED) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Only a published official test can be withdrawn");
            }
            SensitiveActionConfirmation.require(request);
        }
        defaultToPublic(test, stored);
        // Enforce the full checklist on publication, and report a checklist if a metadata edit
        // leaves a published custom test without its required title or subject.
        if (test.getStatus() == Test.Status.PUBLISHED) {
            if (stored.getStatus() != Test.Status.PUBLISHED) {
                testContentService.checkPublishable(test);
                validatePublishedTest(test);
                if (test.getTestType() == Test.TestType.OFFICIAL && stored.getStatus() == Test.Status.DRAFT
                        && test.getValidatedAt() == null) {
                    SensitiveActionConfirmation.require(request,
                            "This official test has not been validated; confirm to publish it anyway");
                }
            } else {
                testContentService.checkPublishedCustomDetails(test);
                validatePublishedTest(test);
                testContentService.checkVisibility(test);
            }
        }
        boolean contentChanged = (officialChange || test.getValidatedAt() != null)
                && reviewedContentChanged(test, testRepository.findStoredContent(test.getId()).orElseThrow());
        if (test.getValidatedAt() != null && contentChanged) {
            test.setValidatedBy(null);
            test.setValidatedAt(null);
        }
        setPublishedAt(test);
        auditTransition(user, test, stored.getStatus());
        if (officialChange && (contentChanged || !Objects.equals(stored.getIsPublic(), test.getIsPublic()))) {
            if (test.getTestType() == Test.TestType.OFFICIAL) {
                test.setOfficialEdit(officialEdits.recordEdit(user, test, "Official test details updated"));
            } else {
                audit.record(user, Action.TEST_UPDATED, test, "Official test details updated");
            }
        }
    }

    private void auditTransition(User user, Test test, Test.Status previousStatus) {
        if (!CurrentUser.isAdmin(user) || previousStatus == test.getStatus()) {
            return;
        }
        if (isWithdrawnCustomTest(test.getTestType(), test.getStatus())) {
            audit.record(user, Action.TEST_MODERATION_WITHDRAWN, test, test.getModerationReason());
            moderationNotifications.notifyAuthor(test, user);
            moderationReports.resolveOpenReports(test, user);
        } else if (test.getTestType() == Test.TestType.OFFICIAL) {
            auditOfficialTransition(user, test, previousStatus);
        }
    }

    private void auditOfficialTransition(User user, Test test, Test.Status previousStatus) {
        if (test.getStatus() == Test.Status.PUBLISHED) {
            audit.record(user, Action.TEST_PUBLISHED, test, "Official test published");
            if (previousStatus == Test.Status.WITHDRAWN) {
                audit.record(user, Action.RANKINGS_RECALCULATED, test, "Official test republished");
            }
        } else if (test.getStatus() == Test.Status.WITHDRAWN) {
            audit.record(user, Action.TEST_WITHDRAWN, test, "Official test withdrawn");
            if (previousStatus == Test.Status.PUBLISHED) {
                audit.record(user, Action.RANKINGS_RECALCULATED, test, "Published official test withdrawn");
            }
        }
    }

    @HandleBeforeLinkSave
    @HandleBeforeLinkDelete
    public void handleTestPreLinkChange(Test test, Object linked) {
        CurrentUser.denyRelationChange();
    }

    @HandleBeforeDelete
    public void handleTestPreDelete(Test test) {
        User user = CurrentUser.get();
        boolean admin = CurrentUser.isAdmin(user);
        checkOfficialByAdmin(test.getTestType(), user);
        if (!admin && !user.getUsername().equals(CurrentUser.usernameOf(test.getAuthor()))) {
            throw new AccessDeniedException("Only the author can modify the test");
        }
        if (!admin && isWithdrawnCustomTest(test.getTestType(), test.getStatus())) {
            throw new AccessDeniedException("The author cannot delete a test withdrawn by moderation");
        }
        if (test.getTestType() == Test.TestType.OFFICIAL) {
            SensitiveActionConfirmation.require(request);
        }
        checkDeletable(test);
        // Nothing cascades from a test: its content is removed here, in the transaction of the request.
        // What is left of its attempts are administrator validations, which are never results (US-ADM-11).
        answerAttemptRepository.deleteAllOfTest(test);
        testAttemptRepository.deleteAll(testAttemptRepository.findByTest(test));
        questionReorderRepository.deleteAllOfTest(test);
        answerOptionRepository.deleteAllOfTest(test);
        questionRepository.deleteAllOfTest(test);
        if (test.getTestType() == Test.TestType.OFFICIAL) {
            audit.record(user, Action.TEST_DELETED, test, "Official test deleted");
        }
    }

    // Stored results and reports must survive (US-EST-09)
    private void checkDeletable(Test test) {
        long attempts = testAttemptRepository.countByTestAndAttemptTypeNot(test, TestAttempt.AttemptType.VALIDATION);
        if (attempts > 0) {
            String alternative = test.getTestType() == Test.TestType.OFFICIAL ? "withdraw it" : "make it private";
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This test cannot be deleted because it has "
                    + attempts + (attempts == 1 ? " attempt" : " attempts") + "; " + alternative + " instead");
        }
        if (reportRepository.existsAboutTest(test)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This test cannot be deleted because it has been reported");
        }
    }

    // Publishing, withdrawing or republishing an official test changes who is eligible for the rankings
    @HandleAfterSave
    public void handleTestPostSave(Test test) {
        if (test.getTestType() == Test.TestType.OFFICIAL) {
            leaderboardService.recalculateAll();
        }
    }

    private void checkOfficialByAdmin(Test.TestType type, User user) {
        if (type == Test.TestType.OFFICIAL && !CurrentUser.isAdmin(user)) {
            throw new AdministrativeAccessDeniedException("Only administrators can manage official tests");
        }
    }

    // Otherwise an official test with results could be made custom to get around the subject rule
    private void checkTypeChange(Test test, TestRepository.TestSnapshot stored) {
        if (test.getTestType() != stored.getTestType() && testAttemptRepository.hasRecordedResults(test.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The type of a test cannot be changed once it has recorded results");
        }
    }

    // The subject of an official test decides which leaderboard its results count in (US-ADM-09)
    private void checkSubjectChange(Test test, TestRepository.TestSnapshot stored) {
        if (test.getSubject() == null || test.getSubject().getId().equals(stored.getSubjectId())) {
            return; // A missing subject is rejected by @NotNull validation
        }
        if (!test.getSubject().isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tests cannot be moved to an archived subject");
        }
        boolean official = stored.getTestType() == Test.TestType.OFFICIAL
                || test.getTestType() == Test.TestType.OFFICIAL;
        if (official && testAttemptRepository.hasRecordedResults(test.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The subject of an official test cannot be changed once it has recorded results");
        }
    }

    private void checkCustomTestStatus(Test test, TestRepository.TestSnapshot stored, boolean author, boolean admin) {
        boolean wasWithdrawn = isWithdrawnCustomTest(stored.getTestType(), stored.getStatus());
        boolean isWithdrawn = isWithdrawnCustomTest(test.getTestType(), test.getStatus());
        boolean customTest = stored.getTestType() == Test.TestType.CUSTOM || test.getTestType() == Test.TestType.CUSTOM;
        if (wasWithdrawn && author) {
            throw new AccessDeniedException("The author cannot change a test withdrawn by moderation");
        }
        if (customTest && test.getTestType() != stored.getTestType()
                && (stored.getStatus() == Test.Status.WITHDRAWN || test.getStatus() == Test.Status.WITHDRAWN)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The test type cannot change during moderation");
        }
        if ((wasWithdrawn || isWithdrawn)
                && !Objects.equals(stored.getAuthorUsername(), CurrentUser.usernameOf(test.getAuthor()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The author cannot change during moderation");
        }
        if (customTest && stored.getStatus() == Test.Status.PUBLISHED && test.getStatus() == Test.Status.DRAFT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A published custom test cannot return to draft");
        }
        if (!isWithdrawn) {
            test.setModerationReason(null);
        } else if (wasWithdrawn) {
            test.setModerationReason(stored.getModerationReason());
        } else {
            requireModerationReason(test, admin);
        }
    }

    private boolean isWithdrawnCustomTest(Test.TestType type, Test.Status status) {
        return type == Test.TestType.CUSTOM && status == Test.Status.WITHDRAWN;
    }

    private void requireModerationReason(Test test, boolean admin) {
        if (!admin) {
            throw new AdministrativeAccessDeniedException("Only administrators can withdraw a test for moderation");
        }
        String reason = test.getModerationReason();
        if (reason == null || reason.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A moderation reason is required");
        }
        test.setModerationReason(reason.strip());
    }

    private void validatePublishedTest(Test test) {
        var errors = validator.validateObject(test);
        if (errors.hasErrors()) {
            throw new RepositoryConstraintViolationException(errors);
        }
    }

    // Publishing a custom draft without choosing a visibility makes it public (US-EST-38)
    private void defaultToPublic(Test test, TestRepository.TestSnapshot stored) {
        if (test.getTestType() == Test.TestType.CUSTOM && stored.getStatus() == Test.Status.DRAFT
                && test.getStatus() == Test.Status.PUBLISHED
                && !Boolean.TRUE.equals(request.getAttribute(QuestionTransactionFilter.VISIBILITY_CHOSEN))) {
            test.setIsPublic(true);
        }
    }

    private void setPublishedAt(Test test) {
        if (test.getStatus() == Test.Status.PUBLISHED && test.getPublishedAt() == null) {
            test.setPublishedAt(Instant.now());
        }
    }
}
