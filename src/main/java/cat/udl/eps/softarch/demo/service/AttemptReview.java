package cat.udl.eps.softarch.demo.service;

import java.util.List;

/**
 * Question-by-question review of a submitted attempt (US-EST-44). Every question is marked
 * CORRECT, INCORRECT or UNANSWERED with the points obtained. The counts are those of the whole
 * attempt, even when the list is filtered by outcome.
 */
public record AttemptReview(Long attemptId, Integer score, Integer maxScore, Counts counts, Outcome filter,
                            List<Item> questions) {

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
