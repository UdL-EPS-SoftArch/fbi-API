package cat.udl.eps.softarch.demo.repository;

import tools.jackson.databind.json.JsonMapper;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Personal best and number of submitted attempts per test of the authenticated user (US-EST-35).
 * The rows arrive aggregated as JSON so Spring Data REST can expose them as a single resource.
 */
public record MyProgress(List<TestProgress> tests) {

    public MyProgress(String aggregatedRows) {
        this(parse(aggregatedRows));
    }

    private static List<TestProgress> parse(String aggregatedRows) {
        if (aggregatedRows == null) {
            return List.of();
        }
        Row[] rows = JsonMapper.shared().readValue(aggregatedRows, Row[].class);
        return Arrays.stream(rows)
                .map(row -> new TestProgress(row.testId(), row.title(), row.testType(), row.attempts(),
                        row.best(), row.leaderboard(), row.leaderboard() != null))
                .sorted(Comparator.comparing(TestProgress::title).thenComparingLong(TestProgress::testId))
                .toList();
    }

    private record Row(long testId, String title, String testType, long attempts, Integer best, Integer leaderboard) {}

    /**
     * @param attemptCount     submitted attempts; attempts in progress, abandoned attempts and previews are not counted
     * @param bestScore        highest submitted score
     * @param leaderboardScore score of the attempt the leaderboard uses; null when no attempt counts for it
     * @param competitive      false for custom tests, administrators and tests that do not count now
     */
    public record TestProgress(long testId, String title, String testType, long attemptCount,
                               Integer bestScore, Integer leaderboardScore, boolean competitive) {}
}
