package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.domain.Question;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import org.springframework.data.rest.core.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
@RepositoryEventHandler
public class AnswerOptionEventHandler {
    final AnswerOptionRepository answerOptionRepository;

    public AnswerOptionEventHandler(AnswerOptionRepository answerOptionRepository) {
        this.answerOptionRepository = answerOptionRepository;
    }

    @HandleBeforeCreate
    public void handleAnswerOptionPreCreate(AnswerOption option) {
        // The question is an existing entity referenced by the request, not modified by it
        checkTargetQuestion(option.getQuestion(), CurrentUser.get());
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
    }

    @HandleBeforeSave
    public void handleAnswerOptionPreSave(AnswerOption option) {
        User user = CurrentUser.get();

        // The incoming entity is already merged with the request body: the current owner is
        // read from the database, and the (possibly new) question is checked as well.
        AnswerOptionRepository.OptionSnapshot stored = answerOptionRepository.findSnapshotById(option.getId())
                .orElseThrow(() -> new AccessDeniedException("Answer option not found"));

        if (!CurrentUser.isAdmin(user) && !user.getUsername().equals(stored.getTestAuthorUsername())) {
            throw new AccessDeniedException("Only the test author can manage its answer options");
        }
        checkTargetQuestion(option.getQuestion(), user);
        if (option.getQuestion() != null) {
            checkNotDuplicate(option.getQuestion().getId(), option.getOptionText(), option.getId());
        }
    }

    @HandleBeforeDelete
    public void handleAnswerOptionPreDelete(AnswerOption option) {
        checkTargetQuestion(option.getQuestion(), CurrentUser.get());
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
        String authorUsername = question.getTest() == null ? null : CurrentUser.usernameOf(question.getTest().getAuthor());
        if (!CurrentUser.isAdmin(user) && !user.getUsername().equals(authorUsername)) {
            throw new AccessDeniedException("Only the test author can manage its answer options");
        }
    }
}
