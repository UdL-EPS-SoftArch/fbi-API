package cat.udl.eps.softarch.demo.repository;

import tools.jackson.databind.json.JsonMapper;

import java.util.Arrays;
import java.util.List;

public record TestStatistics(
        long attemptCount,
        long participatingStudents,
        Double averageScore,
        Integer minScore,
        Integer maxScore,
        List<QuestionStatistics> questionStatistics) {

    private static final int LOW_CORRECT_RATE = 30;

    public TestStatistics(long attemptCount, long participatingStudents, Double averageScore,
                          Integer minScore, Integer maxScore, String questionCounts) {
        this(attemptCount, participatingStudents, averageScore, minScore, maxScore,
                parseQuestionStatistics(questionCounts));
    }

    private static List<QuestionStatistics> parseQuestionStatistics(String questionCounts) {
        if (questionCounts == null) {
            return List.of();
        }
        QuestionCounts[] counts = JsonMapper.shared().readValue(questionCounts, QuestionCounts[].class);
        return Arrays.stream(counts).map(QuestionCounts::toStatistics).toList();
    }

    private record QuestionCounts(long questionId, long evaluated, long correct) {
        QuestionStatistics toStatistics() {
            if (evaluated == 0) {
                return new QuestionStatistics(questionId, null, false);
            }
            double correctRate = 100.0 * correct / evaluated;
            return new QuestionStatistics(questionId, correctRate, correctRate < LOW_CORRECT_RATE);
        }
    }

    public record QuestionStatistics(long questionId, Double correctRate, boolean possiblyWrong) {}
}
