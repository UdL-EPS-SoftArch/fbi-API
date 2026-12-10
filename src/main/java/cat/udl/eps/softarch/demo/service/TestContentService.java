package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.domain.Question;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.repository.QuestionReorderRepository;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
import cat.udl.eps.softarch.demo.repository.ReportRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Rules about the content of a test: its derived maximum score (2.4.3) and the minimum
 * validation required to publish it (2.4.4).
 */
@Service
public class TestContentService {

    private final TestRepository testRepository;
    private final QuestionRepository questionRepository;
    private final AnswerOptionRepository answerOptionRepository;
    private final QuestionReorderRepository questionReorderRepository;
    private final ReportRepository reportRepository;
    private final int minQuestions;

    public TestContentService(TestRepository testRepository, QuestionRepository questionRepository,
                              AnswerOptionRepository answerOptionRepository,
                              QuestionReorderRepository questionReorderRepository,
                              ReportRepository reportRepository,
                              @Value("${app.tests.publication.min-questions:5}") int minQuestions) {
        this.testRepository = testRepository;
        this.questionRepository = questionRepository;
        this.answerOptionRepository = answerOptionRepository;
        this.questionReorderRepository = questionReorderRepository;
        this.reportRepository = reportRepository;
        this.minQuestions = minQuestions;
    }

    /*
     * Removes everything that belongs to a test before the test itself is deleted (US-EST-40), so the
     * database accepts the deletion. Only called for a test without attempts: nothing stored by other
     * users is lost. Runs in the transaction of the DELETE request (QuestionTransactionFilter), so the
     * content and the test are removed together or not at all.
     */
    @Transactional
    public void deleteContent(Long testId) {
        reportRepository.deleteForTest(testId);
        questionReorderRepository.deleteForTest(testId);
        answerOptionRepository.deleteForTest(testId);
        questionRepository.deleteForTest(testId);
    }

    /** TEST.max_score is the sum of the scores of its questions; called whenever they change. */
    public void recalculateMaxScore(Long testId) {
        if (testId == null) {
            return;
        }
        long sum = questionRepository.sumScoresByTestId(testId);
        testRepository.updateMaxScore(testId, (int) sum);
    }

    /** A published official test must be public (2.4.4). Checked on every save of a published test. */
    public void checkVisibility(Test test) {
        if (test.getStatus() == Test.Status.PUBLISHED && !officialIsPublic(test).passed()) {
            throw new PublicationValidationException(PublicationCheck.of(List.of(officialIsPublic(test))));
        }
    }

    /** Throws a PublicationValidationException with the whole checklist when the test cannot be published. */
    public void checkPublishable(Test test) {
        PublicationCheck check = evaluate(test);
        if (!check.publishable()) {
            throw new PublicationValidationException(check);
        }
    }

    /** Publication checklist shared by the editor and publication. */
    public PublicationCheck evaluate(Test test) {
        List<Question> questions = test.getId() == null
                ? List.of()
                : questionRepository.listByTestId(test.getId());
        Map<Long, QuestionRepository.QuestionOptionStats> stats = new HashMap<>();
        if (test.getId() != null) {
            questionRepository.listOptionStatsByTestId(test.getId())
                    .forEach(stat -> stats.put(stat.getQuestionId(), stat));
        }

        List<PublicationCheck.Requirement> requirements = new ArrayList<>();
        boolean hasTitle = StringUtils.hasText(test.getTitle());
        requirements.add(new PublicationCheck.Requirement(PublicationCheck.TITLE_REQUIRED, hasTitle,
                hasTitle ? "The test has a title" : "The test needs a title",
                testField(test, "title")));
        boolean hasSubject = test.getSubject() != null;
        requirements.add(new PublicationCheck.Requirement(PublicationCheck.SUBJECT_REQUIRED, hasSubject,
                hasSubject ? "The test has a subject" : "The test needs a subject",
                testField(test, "subject")));
        boolean enoughQuestions = questions.size() >= minQuestions;
        String questionMinimum = minQuestions == 1 ? "one question" : minQuestions + " questions";
        requirements.add(new PublicationCheck.Requirement(PublicationCheck.HAS_QUESTIONS, enoughQuestions,
                enoughQuestions ? "The test has at least " + questionMinimum
                                : "A test needs at least " + questionMinimum + " to be published",
                testField(test, "questions")));
        boolean positiveMaxScore = test.getMaxScore() != null && test.getMaxScore() > 0;
        requirements.add(new PublicationCheck.Requirement(PublicationCheck.POSITIVE_MAX_SCORE, positiveMaxScore,
                positiveMaxScore ? "The test has a positive maximum score"
                                 : "The test needs a maximum score greater than zero",
                testField(test, "maxScore")));

        for (int i = 0; i < questions.size(); i++) {
            Question question = questions.get(i);
            QuestionRepository.QuestionOptionStats stat = stats.get(question.getId());
            long options = stat == null ? 0 : stat.getOptionCount();
            long correct = stat == null ? 0 : stat.getCorrectCount();
            int number = i + 1;
            PublicationCheck.Target target = new PublicationCheck.Target("QUESTION", null, number, question.getUri());

            boolean hasStatement = StringUtils.hasText(question.getQuestionText());
            requirements.add(new PublicationCheck.Requirement(PublicationCheck.QUESTION_TEXT_REQUIRED, hasStatement,
                    "Question " + number + (hasStatement ? " has a statement" : " needs a statement"),
                    target));
            requirements.add(new PublicationCheck.Requirement(PublicationCheck.MIN_OPTIONS, options >= 2,
                    "Question " + number + (options >= 2 ? " has at least two answer options"
                                                         : " needs at least two answer options"),
                    target));
            boolean withinMax = options <= AnswerOption.MAX_PER_QUESTION;
            requirements.add(new PublicationCheck.Requirement(PublicationCheck.MAX_OPTIONS, withinMax,
                    "Question " + number + (withinMax ? " has at most six answer options"
                                                      : " has more than six answer options"),
                    target));
            String correctMessage = correct == 0 ? " has no correct answer"
                    : correct > 1 ? " has more than one correct answer"
                    : " has exactly one correct answer";
            requirements.add(new PublicationCheck.Requirement(PublicationCheck.ONE_CORRECT_OPTION, correct == 1,
                    "Question " + number + correctMessage, target));
            boolean nonNegativeScore = question.getScore() != null && question.getScore() >= 0;
            requirements.add(new PublicationCheck.Requirement(PublicationCheck.NON_NEGATIVE_SCORE, nonNegativeScore,
                    "Question " + number + (nonNegativeScore ? " has a non-negative score"
                                                            : " needs a score of zero or more"),
                    target));
        }

        if (test.getTestType() == Test.TestType.OFFICIAL) {
            requirements.add(officialIsPublic(test));
        }
        return PublicationCheck.of(requirements);
    }

    private PublicationCheck.Requirement officialIsPublic(Test test) {
        boolean passed = test.getTestType() != Test.TestType.OFFICIAL || Boolean.TRUE.equals(test.getIsPublic());
        return new PublicationCheck.Requirement(PublicationCheck.OFFICIAL_PUBLIC, passed,
                passed ? "The official test is public" : "A published official test must be public",
                testField(test, "isPublic"));
    }

    private PublicationCheck.Target testField(Test test, String field) {
        return new PublicationCheck.Target("TEST", field, null, test.getId() == null ? null : test.getUri());
    }
}
