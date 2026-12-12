package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.AuditEntry.Action;
import cat.udl.eps.softarch.demo.domain.LeaderboardCorrection;
import cat.udl.eps.softarch.demo.domain.LeaderboardPeriod;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.LeaderboardCorrectionRepository;
import cat.udl.eps.softarch.demo.repository.LeaderboardPeriodRepository;
import cat.udl.eps.softarch.demo.repository.LeaderboardRepository;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LeaderboardPeriodService {
    private final LeaderboardPeriodRepository periods;
    private final LeaderboardRepository entries;
    private final TestAttemptRepository attempts;
    private final LeaderboardCorrectionRepository corrections;
    private final AuditLogService audit;
    private final BadgeService badges;

    public LeaderboardPeriodService(LeaderboardPeriodRepository periods, LeaderboardRepository entries,
                                    TestAttemptRepository attempts, LeaderboardCorrectionRepository corrections,
                                    AuditLogService audit, BadgeService badges) {
        this.periods = periods;
        this.entries = entries;
        this.attempts = attempts;
        this.corrections = corrections;
        this.audit = audit;
        this.badges = badges;
    }

    @Transactional
    public void close(User actor, Long periodId, Boolean confirmed, String confirmation) {
        if (actor.getRole() != User.Role.ADMIN) {
            throw new AdministrativeAccessDeniedException("Only administrators can close leaderboard periods");
        }
        if (periodId == null || !Boolean.TRUE.equals(confirmed) || confirmation == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A period ID and explicit confirmation are required");
        }
        LeaderboardPeriod period = periods.findByIdForUpdate(periodId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Leaderboard period not found"));
        String label = period.getStartsAt() == null ? "Periodo inicial" : period.getStartsAt().toString();
        if (!label.equals(confirmation)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The confirmation must match the period label");
        }
        if (period.getEndsAt() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The leaderboard period is already closed");
        }
        if (corrections.existsByPeriodIdAndState(periodId, LeaderboardCorrection.State.PREVIEWED)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A leaderboard correction is in progress");
        }

        Instant boundary = Instant.now().truncatedTo(ChronoUnit.MICROS);
        period.getRankingAttemptIds().clear();
        LeaderboardService.firstAttempts(attempts.listEligibleForRanking())
                .forEach(attempt -> period.getRankingAttemptIds().add(attempt.getId()));
        period.setRankingInputsRecorded(true);
        List<Long> badgeCandidates = entries.listAllForRecalculation().stream()
                .map(entry -> entry.getUser().getId()).distinct().toList();
        entries.archiveActiveEntries(period);
        period.setEndsAt(boundary);
        LeaderboardPeriod next = new LeaderboardPeriod();
        next.setStartsAt(boundary);
        periods.save(next);
        badges.evaluate(badgeCandidates);
        audit.record(actor, Action.LEADERBOARD_PERIOD_CLOSED, period, "Leaderboard period closed manually");
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockActivePeriod() {
        while (true) {
            Long activeId = periods.findActiveId()
                    .orElseThrow(() -> new IllegalStateException("No active leaderboard period"));
            LeaderboardPeriod period = periods.findByIdForUpdate(activeId).orElseThrow();
            if (period.getEndsAt() == null) {
                return;
            }
            // A closure held the lock first. Resolve the new active period after it commits.
        }
    }
}
