package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Leaderboard;
import cat.udl.eps.softarch.demo.domain.Leaderboard.LeaderboardType;
import cat.udl.eps.softarch.demo.domain.LeaderboardPeriod;
import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.LeaderboardRepository;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Recomputes the global and subject leaderboards from the first competitive result per test. */
@Service
public class LeaderboardService {

    private final TestAttemptRepository testAttemptRepository;
    private final LeaderboardRepository leaderboardRepository;
    private final LeaderboardPeriodService periods;
    private final BadgeService badges;

    public LeaderboardService(TestAttemptRepository testAttemptRepository,
                              LeaderboardRepository leaderboardRepository, LeaderboardPeriodService periods,
                              BadgeService badges) {
        this.testAttemptRepository = testAttemptRepository;
        this.leaderboardRepository = leaderboardRepository;
        this.periods = periods;
        this.badges = badges;
    }

    private record StudentTest(Long student, Long test) {}
    record RankingKey(LeaderboardType type, Long student, Long subject) {}

    record RankedStudent(LeaderboardType type, User user, Subject subject, int score, int rank) {
        RankingKey key() {
            return keyOf(type, user, subject);
        }
    }

    private static final class Totals {
        final User user;
        final Subject subject;
        int score;
        int attempts;
        long seconds;

        Totals(User user, Subject subject) {
            this.user = user;
            this.subject = subject;
        }

        void add(int points, int count, long elapsed) {
            score += points;
            attempts += count;
            seconds += elapsed;
        }
    }

    @Transactional
    public void recalculateAll() {
        badges.evaluate(rewriteCurrentRankings());
    }

    @Transactional
    public void recalculateAfterSubmission(Long studentId) {
        Set<Long> candidateIds = rewriteCurrentRankings();
        candidateIds.add(studentId);
        badges.evaluate(candidateIds);
    }

    private Set<Long> rewriteCurrentRankings() {
        periods.lockActivePeriod();
        // A submission made while its test was withdrawn becomes eligible on republication.
        testAttemptRepository.restoreEligibleAttempts();
        return writeCurrent(calculate(testAttemptRepository.listEligibleForRanking(), Map.of()));
    }

    /** Ranking queries supply attempts in submission order within each student and test. */
    static List<TestAttempt> firstAttempts(List<TestAttempt> orderedAttempts) {
        Set<StudentTest> counted = new HashSet<>();
        return orderedAttempts.stream()
                .filter(attempt -> counted.add(new StudentTest(attempt.getUser().getId(), attempt.getTest().getId())))
                .toList();
    }

    List<RankedStudent> calculate(List<TestAttempt> attempts, Map<Long, Integer> correctedScores) {
        Map<RankingKey, Totals> subjectTotals = new LinkedHashMap<>();
        for (TestAttempt attempt : firstAttempts(attempts)) {
            User user = attempt.getUser();
            Subject subject = attempt.getTest().getSubject();
            int score = correctedScores.getOrDefault(attempt.getId(), Objects.requireNonNullElse(attempt.getScore(), 0));
            int seconds = Objects.requireNonNullElse(attempt.getDurationSeconds(), 0);
            subjectTotals.computeIfAbsent(keyOf(LeaderboardType.SUBJECT, user, subject),
                    ignored -> new Totals(user, subject)).add(score, 1, seconds);
        }

        Map<Long, List<Totals>> bySubject = new LinkedHashMap<>();
        Map<Long, Totals> globalTotals = new LinkedHashMap<>();
        for (Totals total : subjectTotals.values()) {
            bySubject.computeIfAbsent(total.subject.getId(), ignored -> new ArrayList<>()).add(total);
            globalTotals.computeIfAbsent(total.user.getId(), ignored -> new Totals(total.user, null))
                    .add(total.score, total.attempts, total.seconds);
        }

        var ranked = new ArrayList<RankedStudent>();
        for (List<Totals> subjectRanking : bySubject.values()) {
            addRanking(ranked, subjectRanking, LeaderboardType.SUBJECT);
        }
        addRanking(ranked, globalTotals.values(), LeaderboardType.GLOBAL);
        return ranked;
    }

    private void addRanking(List<RankedStudent> ranking, Collection<Totals> totals, LeaderboardType type) {
        // Username only orders rows whose score and both tie-breakers are equal.
        var byStanding = Comparator.<Totals>comparingInt(t -> t.score).reversed()
                .thenComparingInt(t -> t.attempts)
                .thenComparingLong(t -> t.seconds);
        List<Totals> sorted = totals.stream().sorted(byStanding.thenComparing(t -> t.user.getUsername())).toList();

        int rank = 0;
        Totals previous = null;
        for (int i = 0; i < sorted.size(); i++) {
            Totals current = sorted.get(i);
            if (previous == null || byStanding.compare(previous, current) != 0) {
                rank = i + 1;
            }
            ranking.add(new RankedStudent(type, current.user, current.subject, current.score, rank));
            previous = current;
        }
    }

    Set<Long> writeCurrent(List<RankedStudent> ranked) {
        List<Leaderboard> existing = leaderboardRepository.listAllForRecalculation();
        Map<RankingKey, Leaderboard> byKey = indexEntries(existing);
        Set<Leaderboard> used = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<Long> candidateIds = new HashSet<>();
        Instant now = Instant.now();
        for (RankedStudent student : ranked) {
            candidateIds.add(student.user().getId());
            Leaderboard entry = byKey.get(student.key());
            if (entry == null) {
                entry = new Leaderboard();
                entry.setUser(student.user());
                entry.setSubject(student.subject());
                entry.setLeaderboardType(student.type());
            }
            used.add(entry);
            if (student.type() == LeaderboardType.GLOBAL || differs(entry, student)) {
                update(entry, student, now);
            }
        }
        for (Leaderboard entry : existing) {
            if (!used.contains(entry)) {
                candidateIds.add(entry.getUser().getId());
                leaderboardRepository.delete(entry);
            }
        }
        return candidateIds;
    }

    Map<RankingKey, Leaderboard> archivedEntries(LeaderboardPeriod period) {
        return indexEntries(leaderboardRepository.listArchivedEntries(period));
    }

    Set<Long> writeArchive(Map<RankingKey, Leaderboard> archived, List<RankedStudent> ranked) {
        Set<Long> candidateIds = new HashSet<>();
        Instant now = Instant.now();
        for (RankedStudent student : ranked) {
            candidateIds.add(student.user().getId());
            Leaderboard entry = archived.get(student.key());
            if (differs(entry, student)) {
                update(entry, student, now);
            }
        }
        return candidateIds;
    }

    static boolean differs(Leaderboard entry, RankedStudent student) {
        return !Objects.equals(entry.getScore(), student.score()) || !Objects.equals(entry.getRank(), student.rank());
    }

    static RankingKey keyOf(LeaderboardType type, User user, Subject subject) {
        return new RankingKey(type, user == null ? null : user.getId(), subject == null ? null : subject.getId());
    }

    private Map<RankingKey, Leaderboard> indexEntries(List<Leaderboard> entries) {
        Map<RankingKey, Leaderboard> indexed = new LinkedHashMap<>();
        for (Leaderboard entry : entries) {
            indexed.putIfAbsent(keyOf(entry.getLeaderboardType(), entry.getUser(), entry.getSubject()), entry);
        }
        return indexed;
    }

    private void update(Leaderboard entry, RankedStudent student, Instant now) {
        entry.setScore(student.score());
        entry.setRank(student.rank());
        entry.setCalculatedAt(now);
        leaderboardRepository.save(entry);
    }
}
