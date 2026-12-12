package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.TestAttempt;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The rule that decides which eligible attempt counts for a test: only the first submission of
 * each user, so a retake never changes a ranking. Shared by the leaderboards and the score
 * breakdown (US-EST-36), which must always show the same totals.
 */
final class CountedAttempts {

    private CountedAttempts() {
    }

    /** Expects the attempts ordered by user, test, submission time and ID. */
    static List<TestAttempt> firstPerUserAndTest(List<TestAttempt> eligible) {
        Set<String> countedTests = new HashSet<>();
        List<TestAttempt> counted = new ArrayList<>();
        for (TestAttempt attempt : eligible) {
            if (countedTests.add(attempt.getUser().getId() + ":" + attempt.getTest().getId())) {
                counted.add(attempt);
            }
        }
        return counted;
    }

    static int score(TestAttempt attempt) {
        return attempt.getScore() == null ? 0 : attempt.getScore();
    }
}
