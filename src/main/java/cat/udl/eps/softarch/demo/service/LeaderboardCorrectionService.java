package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.domain.AuditEntry.Action;
import cat.udl.eps.softarch.demo.domain.Leaderboard;
import cat.udl.eps.softarch.demo.domain.Leaderboard.LeaderboardType;
import cat.udl.eps.softarch.demo.domain.LeaderboardCorrection;
import cat.udl.eps.softarch.demo.domain.LeaderboardCorrection.AttemptImpact;
import cat.udl.eps.softarch.demo.domain.LeaderboardCorrection.Impact;
import cat.udl.eps.softarch.demo.domain.LeaderboardCorrection.Mode;
import cat.udl.eps.softarch.demo.domain.LeaderboardCorrection.State;
import cat.udl.eps.softarch.demo.domain.LeaderboardPeriod;
import cat.udl.eps.softarch.demo.domain.Notification;
import cat.udl.eps.softarch.demo.domain.Question;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.repository.LeaderboardCorrectionRepository;
import cat.udl.eps.softarch.demo.repository.LeaderboardPeriodRepository;
import cat.udl.eps.softarch.demo.repository.NotificationRepository;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.service.LeaderboardService.RankedStudent;
import cat.udl.eps.softarch.demo.service.LeaderboardService.RankingKey;
import cat.udl.eps.softarch.demo.service.TestAttemptService.Regrade;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class LeaderboardCorrectionService {
    private final TestRepository tests;
    private final QuestionRepository questions;
    private final AnswerOptionRepository options;
    private final LeaderboardPeriodRepository periods;
    private final TestAttemptRepository attempts;
    private final LeaderboardCorrectionRepository corrections;
    private final NotificationRepository notifications;
    private final TestAttemptService grading;
    private final LeaderboardService leaderboards;
    private final BadgeService badges;
    private final AuditLogService audit;
    private final ObjectMapper mapper;

    public LeaderboardCorrectionService(TestRepository tests, QuestionRepository questions,
                                        AnswerOptionRepository options, LeaderboardPeriodRepository periods,
                                        TestAttemptRepository attempts, LeaderboardCorrectionRepository corrections,
                                        NotificationRepository notifications, TestAttemptService grading,
                                        LeaderboardService leaderboards, BadgeService badges,
                                        AuditLogService audit, ObjectMapper mapper) {
        this.tests = tests;
        this.questions = questions;
        this.options = options;
        this.periods = periods;
        this.attempts = attempts;
        this.corrections = corrections;
        this.notifications = notifications;
        this.grading = grading;
        this.leaderboards = leaderboards;
        this.badges = badges;
        this.audit = audit;
        this.mapper = mapper;
    }

    @Transactional
    public void preview(User actor, LeaderboardCorrection correction) {
        requireAdministrator(actor);
        if (correction.getTestId() == null || correction.getQuestionId() == null
                || correction.getPeriodId() == null || correction.getMode() == null) {
            throw badRequest("Test, question, period and correction mode are required");
        }
        // Submission and publication take the test lock before the period lock as well.
        Test test = lockTest(correction.getTestId());
        LeaderboardPeriod period = lockPeriod(correction.getPeriodId());
        if (period.getEndsAt() != null) {
            if (correction.getConfirmation() == null) {
                throw conflict("Explicitly reopen the closed period to preview a correction");
            }
            if (!"REOPEN".equals(correction.getConfirmation())) {
                throw badRequest("The confirmation must be REOPEN");
            }
        }
        Plan plan = planCorrection(correction, test, period);
        correction.setFingerprint(plan.fingerprint());
        correction.setChanges(plan.affected().stream().map(AffectedStudent::impact).toList());
        correction.setState(State.PREVIEWED);
    }

    @Transactional
    public void apply(User actor, Long correctionId, String reason) {
        requireAdministrator(actor);
        if (reason == null || reason.isBlank()) {
            throw badRequest("A correction reason is required");
        }
        var target = findTarget(correctionId);
        Test test = tests.lockForContentChange(target.getTestId())
                .orElseThrow(() -> conflict("The correction preview is out of date"));
        LeaderboardPeriod period = lockPeriod(target.getPeriodId());
        LeaderboardCorrection correction = loadPreview(correctionId);

        Plan plan;
        try {
            plan = planCorrection(correction, test, period);
        } catch (ResponseStatusException failure) {
            if (failure.getStatusCode() == HttpStatus.BAD_REQUEST) {
                throw conflict("The correction preview is out of date");
            }
            throw failure;
        }
        if (!correction.getFingerprint().equals(plan.fingerprint())) {
            throw conflict("The correction preview is out of date");
        }

        boolean annulled = correction.getMode() == Mode.ANNUL;
        plan.question().setAnnulled(annulled);
        if (!annulled) {
            for (AnswerOption option : plan.options()) {
                option.setIsCorrect(option.getId().equals(correction.getCorrectOptionId()));
            }
        }
        test.setMaxScore(questions.sumScoresByTestId(test.getId()).intValue());

        plan.grades().forEach(grading::applyRegrade);
        Set<Long> badgeCandidates;
        if (period.getEndsAt() == null) {
            badgeCandidates = leaderboards.writeCurrent(plan.correctedRanks());
        } else {
            badgeCandidates = leaderboards.writeArchive(plan.archived(), plan.correctedRanks());
            if (!Boolean.TRUE.equals(period.getRankingInputsRecorded())) {
                period.getRankingAttemptIds().clear();
                LeaderboardService.firstAttempts(plan.rankingAttempts())
                        .forEach(attempt -> period.getRankingAttemptIds().add(attempt.getId()));
                period.setRankingInputsRecorded(true);
            }
        }
        plan.grades().forEach(grade -> badgeCandidates.add(grade.attempt().getUser().getId()));
        badges.evaluate(badgeCandidates);

        audit.record(actor, Action.LEADERBOARD_CORRECTED, test, reason);
        for (AffectedStudent student : plan.affected()) {
            Notification notification = new Notification();
            notification.setRecipient(student.user());
            notification.setMessage("Your score or leaderboard position changed after a correction to " + test.getTitle());
            notification.setTargetUrl(test.getUri());
            notifications.save(notification);
        }
        correction.setState(State.APPLIED);
    }

    @Transactional
    public void cancel(User actor, Long correctionId) {
        requireAdministrator(actor);
        lockPeriod(findTarget(correctionId).getPeriodId());
        loadPreview(correctionId).setState(State.CANCELLED);
    }

    private Plan planCorrection(LeaderboardCorrection correction, Test test, LeaderboardPeriod period) {
        if (test.getTestType() != Test.TestType.OFFICIAL || test.getStatus() == Test.Status.DRAFT) {
            throw badRequest("Only published or withdrawn official tests can be corrected");
        }
        Question question = questions.listByTestId(test.getId()).stream()
                .filter(item -> item.getId().equals(correction.getQuestionId()))
                .findFirst().orElseThrow(() -> badRequest("The question does not belong to the test"));
        List<AnswerOption> key = options.listByQuestionId(question.getId());
        boolean annulled = correction.getMode() == Mode.ANNUL;
        if (annulled ? correction.getCorrectOptionId() != null
                : key.stream().noneMatch(option -> option.getId().equals(correction.getCorrectOptionId()))) {
            throw badRequest("A regrade requires an answer option from the corrected question");
        }

        List<TestAttempt> submissions = attempts.listCorrectionAttempts(test.getId(), period.getId());
        List<Regrade> grades = submissions.stream()
                .map(attempt -> grading.previewRegrade(attempt, question.getId(), correction.getCorrectOptionId(), annulled))
                .filter(Objects::nonNull).toList();
        var scores = new LinkedHashMap<Long, Integer>();
        grades.forEach(grade -> scores.put(grade.attempt().getId(), grade.correctedScore()));
        List<TestAttempt> rankingAttempts = rankingAttempts(period);
        var originalRanks = leaderboards.calculate(rankingAttempts, Map.of());
        var correctedRanks = leaderboards.calculate(rankingAttempts, scores);

        Map<RankingKey, Leaderboard> archived = Map.of();
        if (period.getEndsAt() != null) {
            archived = leaderboards.archivedEntries(period);
            verifyArchive(archived, originalRanks);
        }

        List<AffectedStudent> affected = affectedStudents(test, grades, originalRanks, correctedRanks);
        String fingerprint = fingerprint(List.of(
                period.getEndsAt() != null, test.getStatus(), test.getIsPublic(),
                question.isAnnulled(), question.getScore(),
                key.stream().map(option -> List.of(option.getId(), Boolean.TRUE.equals(option.getIsCorrect()))).toList(),
                submissions.stream().map(TestAttempt::getId).toList(),
                rankingAttempts.stream().map(TestAttempt::getId).toList(),
                grades.stream().map(Regrade::fingerprintInputs).toList(),
                standings(originalRanks), standings(correctedRanks)));
        return new Plan(question, key, grades, rankingAttempts, archived, correctedRanks, affected, fingerprint);
    }

    private List<TestAttempt> rankingAttempts(LeaderboardPeriod period) {
        if (period.getEndsAt() == null) {
            return attempts.listEligibleForRanking();
        }
        if (!Boolean.TRUE.equals(period.getRankingInputsRecorded())) {
            return attempts.listLegacyRankingAttempts(period.getId());
        }
        List<TestAttempt> frozen = attempts.listFrozenRankingAttempts(period.getId());
        if (frozen.size() != period.getRankingAttemptIds().size()) {
            throw conflict("Some of the historical ranking attempts are missing");
        }
        return frozen;
    }

    private void verifyArchive(Map<RankingKey, Leaderboard> archived, List<RankedStudent> originals) {
        if (archived.size() != originals.size()) {
            throw conflict("The historical ranking inputs could not be verified against its snapshot");
        }
        for (RankedStudent original : originals) {
            Leaderboard entry = archived.get(original.key());
            if (entry == null || LeaderboardService.differs(entry, original)) {
                throw conflict("The historical ranking inputs could not be verified against its snapshot");
            }
        }
    }

    private record StudentImpact(User user, List<Regrade> grades) {}
    private record AffectedStudent(User user, Impact impact) {}

    private List<AffectedStudent> affectedStudents(Test test, List<Regrade> grades,
                                                  List<RankedStudent> original, List<RankedStudent> corrected) {
        var before = original.stream().collect(Collectors.toMap(RankedStudent::key, Function.identity()));
        var after = corrected.stream().collect(Collectors.toMap(RankedStudent::key, Function.identity()));
        Map<Long, StudentImpact> students = new LinkedHashMap<>();
        original.forEach(rank -> students.putIfAbsent(rank.user().getId(), new StudentImpact(rank.user(), new ArrayList<>())));
        for (Regrade grade : grades) {
            User user = grade.attempt().getUser();
            students.computeIfAbsent(user.getId(), ignored -> new StudentImpact(user, new ArrayList<>())).grades().add(grade);
        }

        var affected = new ArrayList<AffectedStudent>();
        for (StudentImpact student : students.values()) {
            User user = student.user();
            var global = LeaderboardService.keyOf(LeaderboardType.GLOBAL, user, null);
            var subject = LeaderboardService.keyOf(LeaderboardType.SUBJECT, user, test.getSubject());
            var changes = student.grades().stream()
                    .filter(grade -> !Objects.equals(grade.attempt().getScore(), grade.correctedScore()))
                    .map(grade -> new AttemptImpact(grade.attempt().getId(), grade.attempt().getScore(), grade.correctedScore()))
                    .toList();
            if (changes.isEmpty() && Objects.equals(rank(before.get(global)), rank(after.get(global)))
                    && Objects.equals(rank(before.get(subject)), rank(after.get(subject)))) {
                continue;
            }
            Integer scoreBefore = null;
            Integer scoreAfter = null;
            if (!changes.isEmpty()) {
                scoreBefore = changes.getFirst().scoreBefore();
                scoreAfter = changes.getFirst().scoreAfter();
            } else if (!student.grades().isEmpty()) {
                scoreBefore = student.grades().getFirst().attempt().getScore();
                scoreAfter = student.grades().getFirst().correctedScore();
            }
            affected.add(new AffectedStudent(user, new Impact(user.getUsername(), scoreBefore, scoreAfter,
                    rank(before.get(global)), rank(after.get(global)), rank(before.get(subject)), rank(after.get(subject)),
                    changes)));
        }
        return affected.stream().sorted(Comparator.comparing(student -> student.impact().username())).toList();
    }

    private Integer rank(RankedStudent student) {
        return student == null ? null : student.rank();
    }

    private List<List<?>> standings(List<RankedStudent> ranks) {
        return ranks.stream().<List<?>>map(rank -> List.of(rank.key(), rank.score(), rank.rank())).toList();
    }

    private String fingerprint(List<?> inputs) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(mapper.writeValueAsBytes(inputs)));
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("SHA-256 is required to validate previews", failure);
        }
    }

    private Test lockTest(Long id) {
        return tests.lockForContentChange(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Official test not found"));
    }

    private LeaderboardPeriod lockPeriod(Long id) {
        return periods.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Leaderboard period not found"));
    }

    private LeaderboardCorrectionRepository.Target findTarget(Long id) {
        if (id == null) {
            throw badRequest("A correction ID is required");
        }
        return corrections.findTarget(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Correction not found"));
    }

    private LeaderboardCorrection loadPreview(Long id) {
        LeaderboardCorrection correction = corrections.findById(id).orElseThrow();
        if (correction.getState() != State.PREVIEWED) {
            throw conflict("Only pending corrections can be applied or cancelled");
        }
        return correction;
    }

    private void requireAdministrator(User actor) {
        if (actor.getRole() != User.Role.ADMIN) {
            throw new AdministrativeAccessDeniedException("Only administrators can correct leaderboard results");
        }
    }

    private ResponseStatusException badRequest(String detail) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, detail);
    }

    private ResponseStatusException conflict(String detail) {
        return new ResponseStatusException(HttpStatus.CONFLICT, detail);
    }

    private record Plan(Question question, List<AnswerOption> options, List<Regrade> grades,
                        List<TestAttempt> rankingAttempts, Map<RankingKey, Leaderboard> archived,
                        List<RankedStudent> correctedRanks, List<AffectedStudent> affected, String fingerprint) {}
}
