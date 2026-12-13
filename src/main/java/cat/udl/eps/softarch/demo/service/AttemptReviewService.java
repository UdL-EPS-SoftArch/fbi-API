package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.AnswerAttempt;
import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.domain.AttemptOption;
import cat.udl.eps.softarch.demo.domain.AttemptQuestion;
import cat.udl.eps.softarch.demo.domain.Question;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.repository.AnswerAttemptRepository;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the review of a submitted attempt from what was recorded when it started (question
 * scores, correct options and texts), so editing the test later does not change it. Attempts
 * that predate the text snapshot fall back to the current texts.
 */
@Service
public class AttemptReviewService {

    private final AnswerAttemptRepository answerAttemptRepository;
    private final AnswerOptionRepository answerOptionRepository;
    private final QuestionRepository questionRepository;

    public AttemptReviewService(AnswerAttemptRepository answerAttemptRepository,
                                AnswerOptionRepository answerOptionRepository,
                                QuestionRepository questionRepository) {
        this.answerAttemptRepository = answerAttemptRepository;
        this.answerOptionRepository = answerOptionRepository;
        this.questionRepository = questionRepository;
    }

    /** @param filter only the questions with this outcome; null for all of them */
    @Transactional(readOnly = true)
    public AttemptReview review(TestAttempt attempt, AttemptReview.Outcome filter) {
        if (attempt.getStatus() != TestAttempt.Status.SUBMITTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The review is available once the attempt is submitted");
        }
        Long testId = attempt.getTest().getId();

        Map<Long, Long> selected = new HashMap<>();
        for (AnswerAttempt answer : answerAttemptRepository.listByAttemptId(attempt.getId())) {
            if (answer.getSelectedOption() != null) {
                selected.put(answer.getQuestion().getId(), answer.getSelectedOption().getId());
            }
        }

        Map<Long, String> optionTexts = new HashMap<>();
        for (AttemptOption option : attempt.getOptionSnapshots()) {
            optionTexts.put(option.getOptionId(), option.getOptionText());
        }
        if (optionTexts.isEmpty()) {
            for (AnswerOption option : answerOptionRepository.listByTestId(testId)) {
                optionTexts.put(option.getId(), option.getOptionText());
            }
        }
        Map<Long, String> currentQuestionTexts = new HashMap<>();
        for (Question question : questionRepository.listByTestId(testId)) {
            currentQuestionTexts.put(question.getId(), question.getQuestionText());
        }

        List<AttemptQuestion> snapshots = new ArrayList<>(attempt.getGradingQuestions());
        List<Long> order = attempt.getQuestionIds();
        if (order != null) {
            snapshots.sort(Comparator.comparingInt(snapshot -> {
                int index = order.indexOf(snapshot.getQuestionId());
                return index < 0 ? Integer.MAX_VALUE : index;
            }));
        } else {
            snapshots.sort(Comparator.comparing(AttemptQuestion::getQuestionId));
        }

        List<AttemptReview.Item> items = new ArrayList<>();
        for (int i = 0; i < snapshots.size(); i++) {
            AttemptQuestion snapshot = snapshots.get(i);
            if (snapshot.isAnnulled()) {
                continue;
            }
            Long selectedId = selected.getOrDefault(snapshot.getQuestionId(), snapshot.getSelectedOptionId());
            Long correctId = snapshot.getCorrectOptionId();
            AttemptReview.Outcome outcome = selectedId == null ? AttemptReview.Outcome.UNANSWERED
                    : selectedId.equals(correctId) ? AttemptReview.Outcome.CORRECT
                    : AttemptReview.Outcome.INCORRECT;
            if (filter != null && filter != outcome) {
                continue;
            }
            int score = snapshot.getQuestionScore() == null ? 0 : snapshot.getQuestionScore();
            String text = snapshot.getQuestionText() != null ? snapshot.getQuestionText()
                    : currentQuestionTexts.get(snapshot.getQuestionId());
            items.add(new AttemptReview.Item(i + 1, snapshot.getQuestionId(), text, outcome, score,
                    outcome == AttemptReview.Outcome.CORRECT ? score : 0, score > 0,
                    option(selectedId, optionTexts), option(correctId, optionTexts)));
        }

        return new AttemptReview(attempt.getId(), attempt.getScore(), attempt.getMaxScore(),
                new AttemptReview.Counts(value(attempt.getCorrectCount()), value(attempt.getIncorrectCount()),
                        value(attempt.getUnansweredCount())),
                filter, items, attempt.isWithdrawn(), attempt.getTestVersion());
    }

    private AttemptReview.Option option(Long id, Map<Long, String> texts) {
        return id == null ? null : new AttemptReview.Option(id, texts.get(id));
    }

    private int value(Integer number) {
        return number == null ? 0 : number;
    }
}
