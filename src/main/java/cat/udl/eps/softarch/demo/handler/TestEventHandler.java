package cat.udl.eps.softarch.demo.handler;

import java.time.Instant;
import java.util.Objects;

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

import cat.udl.eps.softarch.demo.domain.AuditEntry.Action;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.service.AdministrativeAccessDeniedException;
import cat.udl.eps.softarch.demo.service.AuditLogService;
import cat.udl.eps.softarch.demo.service.LeaderboardService;
import cat.udl.eps.softarch.demo.service.TestContentService;

@Component
@RepositoryEventHandler
public class TestEventHandler {
    final TestRepository testRepository;
    final LeaderboardService leaderboardService;
    final TestContentService testContentService;
    final Validator validator;
    private final AuditLogService audit;

    public TestEventHandler(TestRepository testRepository, LeaderboardService leaderboardService,
                            TestContentService testContentService, Validator validator, AuditLogService audit) {
        this.testRepository = testRepository;
        this.leaderboardService = leaderboardService;
        this.testContentService = testContentService;
        this.validator = validator;
        this.audit = audit;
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

    private boolean reviewedContentChanged(Test test) {
        Test stored = testRepository.findStoredContent(test.getId()).orElseThrow();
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

        boolean author = user.getUsername().equals(stored.getAuthorUsername());
        if (!admin) {
            if (!author) {
                throw new AccessDeniedException("Only the author can modify the test");
            }
            checkOfficialByAdmin(stored.getTestType(), user);
            if (!user.getUsername().equals(CurrentUser.usernameOf(test.getAuthor()))) {
                throw new AccessDeniedException("The author of a test cannot be changed");
            }
        }
        checkOfficialByAdmin(test.getTestType(), user);
        checkCustomTestStatus(test, stored, author, admin);
        // Validated when the test becomes published (first publication or republication), with the
        // whole checklist; an already published test only has to keep its visibility rule
        if (test.getStatus() == Test.Status.PUBLISHED) {
            if (stored.getStatus() != Test.Status.PUBLISHED) {
                testContentService.checkPublishable(test);
                validatePublishedTest(test);
            } else {
                validatePublishedTest(test);
                testContentService.checkVisibility(test);
            }
        }
        if (test.getValidatedAt() != null && reviewedContentChanged(test)) {
            test.setValidatedBy(null);
            test.setValidatedAt(null);
        }
        setPublishedAt(test);
        auditTransition(user, test, stored.getStatus());
    }

    private void auditTransition(User user, Test test, Test.Status previousStatus) {
        if (!CurrentUser.isAdmin(user) || previousStatus == test.getStatus()) {
            return;
        }
        if (isWithdrawnCustomTest(test.getTestType(), test.getStatus())) {
            audit.record(user, Action.TEST_MODERATION_WITHDRAWN, test, test.getModerationReason());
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
        checkOfficialByAdmin(test.getTestType(), user);
        if (!CurrentUser.isAdmin(user) && !user.getUsername().equals(CurrentUser.usernameOf(test.getAuthor()))) {
            throw new AccessDeniedException("Only the author can modify the test");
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

    private void setPublishedAt(Test test) {
        if (test.getStatus() == Test.Status.PUBLISHED && test.getPublishedAt() == null) {
            test.setPublishedAt(Instant.now());
        }
    }
}
