package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Builds the score breakdown of one user (US-EST-36). It reads the same eligible attempts and
 * applies the same counting rule as {@link LeaderboardService}, so the subject and global totals
 * always match the leaderboards.
 */
@Service
public class ScoreBreakdownService {

    private static final Comparator<ScoreBreakdown.TestScore> BY_TITLE =
            Comparator.comparing(ScoreBreakdown.TestScore::title,
                            Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                    .thenComparing(ScoreBreakdown.TestScore::testId);

    private final TestAttemptRepository testAttemptRepository;

    public ScoreBreakdownService(TestAttemptRepository testAttemptRepository) {
        this.testAttemptRepository = testAttemptRepository;
    }

    @Transactional(readOnly = true)
    public ScoreBreakdown breakdown(Long userId) {
        Map<Long, Subject> subjects = new LinkedHashMap<>();
        Map<Long, List<ScoreBreakdown.TestScore>> testsBySubject = new LinkedHashMap<>();

        List<TestAttempt> eligible = testAttemptRepository.listEligibleForRankingByUserId(userId);
        for (TestAttempt attempt : LeaderboardService.firstAttempts(eligible)) {
            Test test = attempt.getTest();
            int score = Objects.requireNonNullElse(attempt.getScore(), 0);
            add(subjects, testsBySubject, test,
                    new ScoreBreakdown.TestScore(test.getId(), test.getTitle(), score, true));
        }
        for (Test test : testAttemptRepository.listWithdrawnOfficialTestsSubmittedBy(userId)) {
            add(subjects, testsBySubject, test,
                    new ScoreBreakdown.TestScore(test.getId(), test.getTitle(), 0, false));
        }

        List<ScoreBreakdown.SubjectScore> result = new ArrayList<>();
        int globalTotal = 0;
        for (Map.Entry<Long, List<ScoreBreakdown.TestScore>> entry : testsBySubject.entrySet()) {
            List<ScoreBreakdown.TestScore> tests = entry.getValue();
            tests.sort(BY_TITLE);
            int total = tests.stream().mapToInt(ScoreBreakdown.TestScore::countedScore).sum();
            Subject subject = subjects.get(entry.getKey());
            result.add(new ScoreBreakdown.SubjectScore(subject.getId(), subject.getName(), List.copyOf(tests), total));
            globalTotal += total;
        }
        result.sort(Comparator.comparing(ScoreBreakdown.SubjectScore::subjectName,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                .thenComparing(ScoreBreakdown.SubjectScore::subjectId));
        return new ScoreBreakdown(List.copyOf(result), globalTotal);
    }

    private static void add(Map<Long, Subject> subjects, Map<Long, List<ScoreBreakdown.TestScore>> testsBySubject,
                            Test test, ScoreBreakdown.TestScore score) {
        Subject subject = test.getSubject();
        subjects.putIfAbsent(subject.getId(), subject);
        testsBySubject.computeIfAbsent(subject.getId(), ignored -> new ArrayList<>()).add(score);
    }
}
