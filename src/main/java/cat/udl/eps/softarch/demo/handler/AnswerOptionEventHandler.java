package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.domain.OfficialTestEdit;
import cat.udl.eps.softarch.demo.domain.Question;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.service.AdministrativeAccessDeniedException;
import cat.udl.eps.softarch.demo.service.OfficialTestEditService;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.rest.core.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
@RepositoryEventHandler
public class AnswerOptionEventHandler {
    final AnswerOptionRepository answerOptionRepository;
    final TestRepository tests;
    final JdbcTemplate jdbc;
    private final OfficialTestEditService officialEdits;

    public AnswerOptionEventHandler(AnswerOptionRepository answerOptionRepository, TestRepository tests,
                                    JdbcTemplate jdbc, OfficialTestEditService officialEdits) {
        this.tests = tests;
        this.jdbc = jdbc;
        this.answerOptionRepository = answerOptionRepository;
        this.officialEdits = officialEdits;
    }

    @HandleBeforeCreate
    public void handleAnswerOptionPreCreate(AnswerOption option) {
        // The question is an existing entity referenced by the request, not modified by it
        checkTargetQuestion(option.getQuestion(), CurrentUser.get());
        // Locked before counting, so two concurrent requests cannot add a seventh option
        lockTest(option.getQuestion());
        if (option.getQuestion() == null) {
            return; // Rejected by @NotNull validation
        }
        Long questionId = option.getQuestion().getId();

        if (answerOptionRepository.countByQuestionId(questionId) >= AnswerOption.MAX_PER_QUESTION) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A question can have at most six answer options");
        }
        checkNotDuplicate(questionId, option.getOptionText(), null);

        // Without an explicit position, the new option goes after the existing ones
        if (option.getOrderIndex() == null) {
            option.setOrderIndex(answerOptionRepository.maxOrderIndex(questionId) + 1);
        }
        officialEdits.preserveLegacyReviewText(option.getQuestion().getTest());
        tests.clearValidation(option.getQuestion().getTest().getId());
    }

    @HandleBeforeSave
    public void handleAnswerOptionPreSave(AnswerOption option) {
        User user = CurrentUser.get();

        // The incoming entity is already merged with the request body: the current owner is
        // read from the database, and the (possibly new) question is checked as well.
        AnswerOptionRepository.OptionSnapshot stored = answerOptionRepository.findSnapshotById(option.getId())
                .orElseThrow(() -> new AccessDeniedException("Answer option not found"));

        checkTestAccess(user, stored.getTestType(), stored.getTestAuthorUsername());
        checkTargetQuestion(option.getQuestion(), user);
        if (option.getQuestion() == null) {
            return; // Rejected by @NotNull validation
        }

        Long sourceTest = stored.getTestId();
        Long targetTest = option.getQuestion().getTest().getId();
        // Moving an option changes both tests. Lock them in ID order for concurrent moves.
        Test firstLocked = tests.lockForContentChange(Math.min(sourceTest, targetTest)).orElseThrow();
        boolean movedBetweenTests = !sourceTest.equals(targetTest);
        Test secondLocked = movedBetweenTests
                ? tests.lockForContentChange(Math.max(sourceTest, targetTest)).orElseThrow() : firstLocked;
        stored = answerOptionRepository.findSnapshotById(option.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "The answer option was deleted"));
        if (!option.hasPersistenceVersion(stored.getPersistenceVersion())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The answer option was edited concurrently");
        }
        boolean movedBetweenQuestions = !Objects.equals(stored.getQuestionId(), option.getQuestion().getId());
        boolean changedCorrectness = !Objects.equals(stored.getIsCorrect(), option.getIsCorrect());
        if (movedBetweenQuestions
                || !Objects.equals(stored.getOptionText(), option.getOptionText())
                || changedCorrectness
                || !Objects.equals(stored.getOrderIndex(), option.getOrderIndex())) {
            Test source = sourceTest.equals(firstLocked.getId()) ? firstLocked : secondLocked;
            Test target = targetTest.equals(firstLocked.getId()) ? firstLocked : secondLocked;
            officialEdits.preserveLegacyReviewText(source);
            tests.clearValidation(sourceTest);
            OfficialTestEdit sourceEdit = null;
            if (movedBetweenTests) {
                officialEdits.preserveLegacyReviewText(target);
                tests.clearValidation(targetTest);
                sourceEdit = officialEdits.recordEdit(user, source, "Answer option moved to another test");
            }
            boolean replacesKey = Boolean.TRUE.equals(option.getIsCorrect()) && (changedCorrectness || movedBetweenQuestions);
            OfficialTestEdit targetEdit = officialEdits.recordEdit(user, target, "Answer option updated",
                    replacesKey ? option : null);
            option.setOfficialEdit(targetEdit != null ? targetEdit : sourceEdit);
        }
        checkNotDuplicate(option.getQuestion().getId(), option.getOptionText(), option.getId());
    }

    // A question has a single correct answer: marking an option unmarks the previous one.
    // It runs after saving because a new option has no id before (QuestionTransactionFilter
    // keeps both writes in the request transaction).
    @HandleAfterCreate
    public void handleAnswerOptionPostCreate(AnswerOption option) {
        option.setOfficialEdit(officialEdits.recordEdit(CurrentUser.get(), option.getQuestion().getTest(),
                "Answer option added", Boolean.TRUE.equals(option.getIsCorrect()) ? option : null));
        unmarkOtherCorrectOptions(option);
    }

    @HandleAfterSave
    public void handleAnswerOptionPostSave(AnswerOption option) {
        unmarkOtherCorrectOptions(option);
    }

    private void unmarkOtherCorrectOptions(AnswerOption option) {
        if (Boolean.TRUE.equals(option.getIsCorrect()) && option.getQuestion() != null) {
            answerOptionRepository.unmarkOtherCorrectOptions(option.getQuestion().getId(), option.getId());
        }
    }

    @HandleBeforeDelete
    public void handleAnswerOptionPreDelete(AnswerOption option) {
        checkTargetQuestion(option.getQuestion(), CurrentUser.get());
        lockTest(option.getQuestion());
        officialEdits.preserveLegacyReviewText(option.getQuestion().getTest());
        tests.clearValidation(option.getQuestion().getTest().getId());
        jdbc.update("UPDATE attempt_question_snapshot SET selected_option_id = ? WHERE question_id = ? " +
                "AND attempt_id IN (SELECT attempt_id FROM answer_attempt WHERE selected_option_id = ?)",
                option.getId(), option.getQuestion().getId(), option.getId());
        jdbc.update("UPDATE answer_attempt SET selected_option_id = NULL WHERE selected_option_id = ?", option.getId());
        officialEdits.recordEdit(CurrentUser.get(), option.getQuestion().getTest(), "Answer option deleted");
    }

    private void lockTest(Question question) {
        if (question != null && question.getTest() != null) {
            tests.lockForContentChange(question.getTest().getId()).orElseThrow();
        }
    }

    private void checkNotDuplicate(Long questionId, String text, Long optionId) {
        if (text != null && answerOptionRepository.existsDuplicate(questionId, text, optionId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate answer option");
        }
    }

    private void checkTargetQuestion(Question question, User user) {
        if (question == null) {
            return; // Rejected by @NotNull validation
        }
        Test test = question.getTest();
        checkTestAccess(user, test == null ? null : test.getTestType(),
                test == null ? null : CurrentUser.usernameOf(test.getAuthor()));
    }

    private void checkTestAccess(User user, Test.TestType type, String authorUsername) {
        if (CurrentUser.isAdmin(user)) {
            return;
        }
        if (type == Test.TestType.OFFICIAL) {
            throw new AdministrativeAccessDeniedException("Only administrators can manage official test answer options");
        }
        if (!user.getUsername().equals(authorUsername)) {
            throw new AccessDeniedException("Only the test author can manage its answer options");
        }
    }
}
