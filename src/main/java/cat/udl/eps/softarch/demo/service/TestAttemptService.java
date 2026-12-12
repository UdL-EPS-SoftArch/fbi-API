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
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import org.springframework.stereotype.Service;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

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
    private final TestAttemptRepository attempts;
    private final LeaderboardPeriodService periods;
    private final LeaderboardService leaderboards;
    private final BadgeService badges;

    public TestAttemptService(QuestionRepository questionRepository,
                              AnswerOptionRepository answerOptionRepository,
                              AnswerAttemptRepository answerAttemptRepository,
                              TestRepository testRepository, TestAttemptRepository attempts,
                              LeaderboardPeriodService periods, LeaderboardService leaderboards,
                              BadgeService badges) {
        this.questionRepository = questionRepository;
        this.answerOptionRepository = answerOptionRepository;
        this.answerAttemptRepository = answerAttemptRepository;
        this.testRepository = testRepository;
        this.attempts = attempts;
        this.periods = periods;
        this.leaderboards = leaderboards;
        this.badges = badges;
    }

    /**
     * Grades the attempt and fills in score, counters, duration, submittedAt and
     * countsForLeaderboard. Called by the event handler right before the attempt is saved
     * with status SUBMITTED, so the entity is persisted by the caller afterwards.
     */
    @Transactional
    public void submit(TestAttempt attempt) {
        testRepository.lockForContentChange(attempt.getTest().getId()).orElseThrow();
        gradeSubmission(attempt, Clock.systemUTC());
    }

    @Transactional
    public void submitExpiredAttempt(TestAttemptRepository.ExpiringAttempt candidate, Instant cutoff, Clock clock) {
        testRepository.lockForContentChange(candidate.getTestId()).orElseThrow();
        // A manual submission or another scheduler may have completed it while we waited for the lock.
        var expired = attempts.findExpiredAttempt(candidate.getId(), cutoff);
        if (expired.isEmpty()) {
            return;
        }
        TestAttempt attempt = expired.get();
        gradeSubmission(attempt, clock);
        attempts.save(attempt);
        updateSubmissionAwards(attempt);
    }

    public void updateSubmissionAwards(TestAttempt attempt) {
        if (Boolean.TRUE.equals(attempt.getOfficialRetake())) {
            return;
        }
        if (Boolean.TRUE.equals(attempt.getCountsForLeaderboard())) {
            leaderboards.recalculateAfterSubmission(attempt.getUser().getId());
        } else if (attempt.getAttemptType() == TestAttempt.AttemptType.REGULAR
                && attempt.getTest().getTestType() == Test.TestType.OFFICIAL) {
            badges.evaluate(List.of(attempt.getUser().getId()));
        }
    }

    private void gradeSubmission(TestAttempt attempt, Clock clock) {
        Long testId = attempt.getTest().getId();
        if (isRegularStudentOfficialAttempt(attempt)) {
            // Withdrawn official tests can also count later if they are republished.
            periods.lockActivePeriod();
            // Older data can contain several open attempts for the same student and test.
            attempt.setOfficialRetake(attempts.hasOfficialSubmission(
                    attempt.getUser().getId(), testId, attempt.getId()));
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);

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
            Long selectedId = selection(answer, snapshot);
            if (answer == null && questionsById.containsKey(snapshot.getQuestionId())) {
                answer = new AnswerAttempt();
                answer.setAttempt(attempt);
                answer.setQuestion(questionsById.get(snapshot.getQuestionId()));
            }
            Grade grade = grade(snapshot, selectedId);
            score += grade.score();
            correct += grade.correct();
            incorrect += grade.incorrect();
            unanswered += grade.unanswered();
            if (answer != null) {
                gradeAnswer(answer, grade);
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
            AttemptQuestion snapshot = new AttemptQuestion(question.getId(), question.getScore(),
                    correctOptions.get(question.getId()), question.getQuestionText());
            snapshot.setAnnulled(question.isAnnulled());
            attempt.getGradingQuestions().add(snapshot);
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

    private record Grade(int score, int correct, int incorrect, int unanswered) {
        static final Grade EMPTY = new Grade(0, 0, 0, 0);

        Grade add(Grade other) {
            return new Grade(score + other.score, correct + other.correct,
                    incorrect + other.incorrect, unanswered + other.unanswered);
        }

        Grade replace(Grade old, Grade replacement) {
            return new Grade(score - old.score + replacement.score, correct - old.correct + replacement.correct,
                    incorrect - old.incorrect + replacement.incorrect, unanswered - old.unanswered + replacement.unanswered);
        }
    }

    record Regrade(TestAttempt attempt, TestAttempt fallbackSnapshot, AnswerAttempt answer,
                   AttemptQuestion originalQuestion, AttemptQuestion correctedQuestion, Long selectedId,
                   Grade before, Grade after) {
        int correctedScore() {
            return after.score();
        }

        List<?> fingerprintInputs() {
            return List.of(attempt.getId(), originalQuestion, correctedQuestion,
                    Objects.toString(selectedId, ""), before, after);
        }
    }

    Regrade previewRegrade(TestAttempt attempt, Long questionId, Long correctOptionId, boolean annulled) {
        TestAttempt fallback = null;
        if (!Boolean.TRUE.equals(attempt.getGradingSnapshotRecorded())) {
            fallback = new TestAttempt();
            fallback.setTest(attempt.getTest());
            var originalIds = attempt.getQuestionIds();
            recordSnapshot(fallback, questionRepository.listByTestId(attempt.getTest().getId()).stream()
                    .filter(question -> originalIds == null || originalIds.contains(question.getId()))
                    .toList());
        }
        var snapshots = (fallback == null ? attempt : fallback).getGradingQuestions();
        AttemptQuestion original = snapshots.stream().filter(question -> questionId.equals(question.getQuestionId()))
                .findFirst().orElse(null);
        if (original == null) {
            return null;
        }
        Map<Long, AnswerAttempt> answers = new HashMap<>();
        for (AnswerAttempt answer : answerAttemptRepository.listByAttemptId(attempt.getId())) {
            answers.put(answer.getQuestion().getId(), answer);
        }
        Grade before = new Grade(value(attempt.getScore()), value(attempt.getCorrectCount()),
                value(attempt.getIncorrectCount()), value(attempt.getUnansweredCount()));
        if (fallback != null || attempt.getCorrectCount() == null || attempt.getIncorrectCount() == null
                || attempt.getUnansweredCount() == null) {
            Grade recovered = Grade.EMPTY;
            for (AttemptQuestion snapshot : snapshots) {
                AnswerAttempt stored = answers.get(snapshot.getQuestionId());
                var existing = grade(snapshot, selection(stored, snapshot));
                if (stored != null && contradictsGrade(stored, existing)) {
                    throw unrecoverableGrade();
                }
                recovered = recovered.add(existing);
            }
            if (recovered.score() != before.score()
                    || differs(attempt.getCorrectCount(), recovered.correct())
                    || differs(attempt.getIncorrectCount(), recovered.incorrect())
                    || differs(attempt.getUnansweredCount(), recovered.unanswered())) {
                throw unrecoverableGrade();
            }
            before = recovered;
        }

        AnswerAttempt answer = answers.get(questionId);
        Long selectedId = selection(answer, original);
        var corrected = new AttemptQuestion(questionId, original.getQuestionScore(), correctOptionId,
                original.getQuestionText());
        corrected.setSelectedOptionId(selectedId);
        corrected.setAnnulled(annulled);
        return new Regrade(attempt, fallback, answer, original, corrected, selectedId, before,
                before.replace(grade(original, selectedId), grade(corrected, selectedId)));
    }

    void applyRegrade(Regrade regrade) {
        TestAttempt attempt = regrade.attempt();
        if (regrade.fallbackSnapshot() != null) {
            attempt.getGradingQuestions().addAll(regrade.fallbackSnapshot().getGradingQuestions());
            attempt.getOptionSnapshots().addAll(regrade.fallbackSnapshot().getOptionSnapshots());
            attempt.setGradingSnapshotRecorded(true);
        }
        attempt.getGradingQuestions().remove(regrade.originalQuestion());
        attempt.getGradingQuestions().add(regrade.correctedQuestion());
        attempt.setScore(regrade.after().score());
        attempt.setCorrectCount(regrade.after().correct());
        attempt.setIncorrectCount(regrade.after().incorrect());
        attempt.setUnansweredCount(regrade.after().unanswered());
        if (regrade.answer() != null) {
            gradeAnswer(regrade.answer(), grade(regrade.correctedQuestion(), regrade.selectedId()));
        }
    }

    private Long selection(AnswerAttempt answer, AttemptQuestion snapshot) {
        return answer != null && answer.getSelectedOption() != null
                ? answer.getSelectedOption().getId() : snapshot.getSelectedOptionId();
    }

    private Grade grade(AttemptQuestion snapshot, Long selectedId) {
        if (snapshot.isAnnulled()) {
            return Grade.EMPTY;
        }
        if (selectedId == null) {
            return new Grade(0, 0, 0, 1);
        }
        return isCorrect(selectedId, snapshot.getCorrectOptionId())
                ? new Grade(value(snapshot.getQuestionScore()), 1, 0, 0) : new Grade(0, 0, 1, 0);
    }

    private void gradeAnswer(AnswerAttempt answer, Grade grade) {
        answer.setIsCorrect(grade.correct() == 1);
        answer.setAwardedScore(BigDecimal.valueOf(grade.score()));
    }

    private int value(Integer number) {
        return number == null ? 0 : number;
    }

    private boolean differs(Integer recorded, int recovered) {
        return recorded != null && recorded != recovered;
    }

    private boolean contradictsGrade(AnswerAttempt answer, Grade grade) {
        return (answer.getIsCorrect() != null && answer.getIsCorrect() != (grade.correct() == 1))
                || (answer.getAwardedScore() != null
                    && answer.getAwardedScore().compareTo(BigDecimal.valueOf(grade.score())) != 0);
    }

    private ResponseStatusException unrecoverableGrade() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "The original attempt grade cannot be reconstructed");
    }

    private int awardedPoints(Question question, Long selectedOptionId, Long correctOptionId) {
        return !question.isAnnulled() && isCorrect(selectedOptionId, correctOptionId)
                ? value(question.getScore()) : 0;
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
                && !Boolean.TRUE.equals(attempt.getOfficialRetake())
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
