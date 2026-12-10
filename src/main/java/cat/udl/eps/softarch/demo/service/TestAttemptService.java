package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.AnswerAttempt;
import cat.udl.eps.softarch.demo.domain.AttemptOption;
import cat.udl.eps.softarch.demo.domain.AttemptQuestion;
import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.domain.Question;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.domain.TestPreview;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.AnswerAttemptRepository;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import org.springframework.stereotype.Service;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Automatic grading of a submitted attempt (2.4.3) and leaderboard eligibility (2.4.2).
 * Everything is computed on the server; the client only changes the attempt status.
 */
@Service
public class TestAttemptService {

    private final QuestionRepository questionRepository;
    private final AnswerOptionRepository answerOptionRepository;
    private final AnswerAttemptRepository answerAttemptRepository;
    private final TestRepository testRepository;
    private final LeaderboardPeriodService periods;

    public TestAttemptService(QuestionRepository questionRepository,
                              AnswerOptionRepository answerOptionRepository,
                              AnswerAttemptRepository answerAttemptRepository,
                              TestRepository testRepository, LeaderboardPeriodService periods) {
        this.questionRepository = questionRepository;
        this.answerOptionRepository = answerOptionRepository;
        this.answerAttemptRepository = answerAttemptRepository;
        this.testRepository = testRepository;
        this.periods = periods;
    }

    /**
     * Grades the attempt and fills in score, counters, duration, submittedAt and
     * countsForLeaderboard. Called by the event handler right before the attempt is saved
     * with status SUBMITTED, so the entity is persisted by the caller afterwards.
     */
    @Transactional
    public void submit(TestAttempt attempt) {
        Long testId = attempt.getTest().getId();
        testRepository.lockForContentChange(testId).orElseThrow();
        if (isRegularStudentOfficialAttempt(attempt)) {
            // Withdrawn official tests can also count later if they are republished.
            periods.lockActivePeriod();
        }
        Instant now = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);

        List<Question> currentQuestions = questionRepository.listByTestId(testId);
        Map<Long, Question> questionsById = new HashMap<>();
        currentQuestions.forEach(question -> questionsById.put(question.getId(), question));
        Map<Long, AnswerAttempt> answers = new HashMap<>();
        for (AnswerAttempt answer : answerAttemptRepository.listByAttemptId(attempt.getId())) {
            answers.put(answer.getQuestion().getId(), answer);
        }

        // Attempts created before snapshots existed use their remaining recorded question order.
        List<AttemptQuestion> gradingQuestions;
        if (Boolean.TRUE.equals(attempt.getGradingSnapshotRecorded())) {
            gradingQuestions = List.copyOf(attempt.getGradingQuestions());
        } else {
            List<Long> originalIds = attempt.getQuestionIds();
            recordSnapshot(attempt, currentQuestions.stream()
                    .filter(question -> originalIds == null || originalIds.contains(question.getId()))
                    .toList());
            gradingQuestions = List.copyOf(attempt.getGradingQuestions());
        }

        int score = 0;
        int correct = 0;
        int incorrect = 0;
        int unanswered = 0;
        for (AttemptQuestion snapshot : gradingQuestions) {
            AnswerAttempt answer = answers.get(snapshot.getQuestionId());
            Long selectedId = answer != null && answer.getSelectedOption() != null
                    ? answer.getSelectedOption().getId() : snapshot.getSelectedOptionId();
            if (answer == null && questionsById.containsKey(snapshot.getQuestionId())) {
                answer = new AnswerAttempt();
                answer.setAttempt(attempt);
                answer.setQuestion(questionsById.get(snapshot.getQuestionId()));
            }
            boolean isCorrect = isCorrect(selectedId, snapshot.getCorrectOptionId());
            int points = isCorrect && snapshot.getQuestionScore() != null ? snapshot.getQuestionScore() : 0;
            score += points;
            if (selectedId == null) unanswered++;
            else if (isCorrect) correct++;
            else incorrect++;
            if (answer != null) {
                answer.setIsCorrect(isCorrect);
                answer.setAwardedScore(BigDecimal.valueOf(points));
                if (selectedId == null) answer.setAnsweredAt(null);
                answerAttemptRepository.save(answer);
            }
        }

        attempt.setStatus(TestAttempt.Status.SUBMITTED);
        attempt.setSubmittedAt(now);
        attempt.setScore(score);
        attempt.setCorrectCount(correct);
        attempt.setIncorrectCount(incorrect);
        attempt.setUnansweredCount(unanswered);
        attempt.setDurationSeconds(attempt.getStartedAt() == null
                ? 0
                : (int) Duration.between(attempt.getStartedAt(), now).getSeconds());
        attempt.setCountsForLeaderboard(isEligibleForLeaderboard(attempt));
    }

    /**
     * Records what the attempt is graded against: for each question its score, correct option and
     * text, and the text of every option, as they are now. The review of a submitted attempt
     * (US-EST-44) is built from this, so later edits of the test do not change it.
     */
    public void recordSnapshot(TestAttempt attempt, List<Question> questions) {
        Long testId = attempt.getTest().getId();
        Map<Long, Long> correctOptions = new HashMap<>();
        for (AnswerOption option : answerOptionRepository.listCorrectByTestId(testId)) {
            correctOptions.putIfAbsent(option.getQuestion().getId(), option.getId());
        }
        java.util.Set<Long> questionIds = new java.util.HashSet<>();
        for (Question question : questions) {
            questionIds.add(question.getId());
            attempt.getGradingQuestions().add(new AttemptQuestion(question.getId(), question.getScore(),
                    correctOptions.get(question.getId()), question.getQuestionText()));
        }
        for (AnswerOption option : answerOptionRepository.listByTestId(testId)) {
            if (questionIds.contains(option.getQuestion().getId())) {
                attempt.getOptionSnapshots().add(new AttemptOption(option.getQuestion().getId(), option.getId(),
                        option.getOptionText(), option.getOrderIndex()));
            }
        }
        attempt.setGradingSnapshotRecorded(true);
    }

    private boolean isCorrect(Long selectedOptionId, Long correctOptionId) {
        return selectedOptionId != null && selectedOptionId.equals(correctOptionId);
    }

    private int awardedPoints(Question question, Long selectedOptionId, Long correctOptionId) {
        return isCorrect(selectedOptionId, correctOptionId) && question.getScore() != null
                ? question.getScore() : 0;
    }

    @Transactional
    public int gradePreview(TestPreview preview, User user) {
        if (preview.getTest() == null || preview.getTest().getId() == null || preview.getAnswers() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Test and answers are required");
        }
        Test test = testRepository.lockForContentChange(preview.getTest().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Test not found"));
        boolean author = test.getAuthor() != null && user.getUsername().equals(test.getAuthor().getUsername());
        boolean official = test.getTestType() == Test.TestType.OFFICIAL;
        if (official && user.getRole() != User.Role.ADMIN) {
            throw new AdministrativeAccessDeniedException("Only administrators can grade official test previews");
        }
        if (!author && !(official && test.getStatus() == Test.Status.DRAFT)) {
            throw new AccessDeniedException("Only the author or an administrator reviewing an official draft can grade a preview");
        }
        List<Question> questions = questionRepository.listByTestId(test.getId());
        Map<Long, Question> byId = new HashMap<>();
        questions.forEach(question -> byId.put(question.getId(), question));
        Map<Long, Long> correct = new HashMap<>();
        for (AnswerOption option : answerOptionRepository.listCorrectByTestId(test.getId())) {
            correct.putIfAbsent(option.getQuestion().getId(), option.getId());
        }
        Map<Long, Long> selected = new HashMap<>();
        for (TestPreview.PreviewAnswer answer : preview.getAnswers()) {
            if (answer == null || answer.getQuestionId() == null || !byId.containsKey(answer.getQuestionId())
                    || selected.containsKey(answer.getQuestionId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or duplicate question");
            }
            if (answer.getSelectedOptionId() != null
                    && !answerOptionRepository.existsByIdAndQuestionId(answer.getSelectedOptionId(), answer.getQuestionId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Option does not belong to question");
            }
            selected.put(answer.getQuestionId(), answer.getSelectedOptionId());
        }
        int score = 0;
        for (Question question : questions) {
            score += awardedPoints(question, selected.get(question.getId()), correct.get(question.getId()));
        }
        return score;
    }

    /**
     * Student, official test currently published and public, regular (non validation) attempt.
     * The attempt user and test cannot change once created (see TestAttemptEventHandler).
     */
    private boolean isEligibleForLeaderboard(TestAttempt attempt) {
        return isRegularStudentOfficialAttempt(attempt)
                && attempt.getTest().getStatus() == Test.Status.PUBLISHED
                && Boolean.TRUE.equals(attempt.getTest().getIsPublic());
    }

    private boolean isRegularStudentOfficialAttempt(TestAttempt attempt) {
        User user = attempt.getUser();
        return user != null
                && user.getRole() == User.Role.STUDENT
                && attempt.getAttemptType() == TestAttempt.AttemptType.REGULAR
                && attempt.getTest().getTestType() == Test.TestType.OFFICIAL;
    }
}
