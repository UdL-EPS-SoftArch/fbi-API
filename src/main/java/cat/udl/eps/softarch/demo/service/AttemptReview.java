package cat.udl.eps.softarch.demo.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/**
 * Question-by-question review of a submitted attempt (US-EST-44). Every question is marked
 * CORRECT, INCORRECT or UNANSWERED with the points obtained. The counts are those of the whole
 * attempt, even when the list is filtered by outcome. withdrawn says that the test has been
 * withdrawn, so the attempt does not count (US-EST-37).
 */
public record AttemptReview(Long attemptId, Integer score, Integer maxScore, Counts counts, Outcome filter,
                            List<Item> questions, boolean withdrawn,
                            @JsonInclude(JsonInclude.Include.NON_NULL) Long testVersion) {

    public enum Outcome {
        CORRECT, INCORRECT, UNANSWERED
    }

    public record Counts(int correct, int incorrect, int unanswered) {
    }

    /**
     * position is the 1-based order the user saw. scored is false for questions worth zero points,
     * which still show whether the answer was correct. selectedOption is null when unanswered.
     */
    public record Item(int position, Long questionId, String questionText, Outcome outcome, int score,
                       int awardedScore, boolean scored, Option selectedOption, Option correctOption) {
    }

    public record Option(Long id, String text) {
    }
}
