package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.domain.AuditEntry.Action;
import cat.udl.eps.softarch.demo.domain.OfficialTestEdit;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class OfficialTestEditService {
    private final TestAttemptRepository attempts;
    private final AuditLogService audit;
    private final JdbcTemplate jdbc;

    public OfficialTestEditService(TestAttemptRepository attempts, AuditLogService audit, JdbcTemplate jdbc) {
        this.attempts = attempts;
        this.audit = audit;
        this.jdbc = jdbc;
    }

    public OfficialTestEdit recordEdit(User actor, Test test, String reason) {
        return recordEdit(actor, test, reason, null);
    }

    /**
     * Called with the test locked for content changes, like starting and submitting attempts.
     * A content edit to a test with submitted attempts creates a new version, official or custom
     * (US-ADM-31): past attempts keep the version they were taken on. Only official edits are
     * audited and can offer the leaderboard correction, since custom tests do not rank.
     */
    public OfficialTestEdit recordEdit(User actor, Test test, String reason, AnswerOption replacementKey) {
        boolean official = test.getTestType() == Test.TestType.OFFICIAL;
        if (official) {
            audit.record(actor, Action.TEST_UPDATED, test, reason);
        }
        long count = attempts.countByTestIdAndStatusAndAttemptType(
                test.getId(), TestAttempt.Status.SUBMITTED, TestAttempt.AttemptType.REGULAR);
        if (count == 0) {
            return null;
        }
        long version = test.getContentVersion() + 1;
        test.setContentVersion(version);
        boolean offerCorrection = official && replacementKey != null && attempts.hasResultsAffectedByAnswerKey(
                test.getId(), replacementKey.getQuestion().getId(), replacementKey.getId());
        return new OfficialTestEdit(version, count, offerCorrection);
    }

    /** Preserve the text an older review falls back to before changing the live questions or options. */
    public void preserveLegacyReviewText(Test test) {
        jdbc.update("""
            UPDATE attempt_question_snapshot s
            SET question_text = (SELECT q.question_text FROM question q WHERE q.id = s.question_id)
            WHERE s.question_text IS NULL AND s.attempt_id IN
                (SELECT a.id FROM test_attempt a WHERE a.test_id = ? AND a.test_version IS NULL)
            """, test.getId());
        jdbc.update("""
            INSERT INTO attempt_option_snapshot (attempt_id, question_id, option_id, option_text, order_index)
            SELECT s.attempt_id, s.question_id, o.id, o.option_text, o.order_index
            FROM attempt_question_snapshot s
            JOIN test_attempt a ON a.id = s.attempt_id
            JOIN answer_option o ON o.question_id = s.question_id
            WHERE a.test_id = ? AND a.test_version IS NULL AND NOT EXISTS
                (SELECT 1 FROM attempt_option_snapshot original WHERE original.attempt_id = a.id)
            """, test.getId());
        jdbc.update("UPDATE test_attempt SET test_version = ? WHERE test_id = ? AND test_version IS NULL",
                Test.INITIAL_CONTENT_VERSION, test.getId());
    }
}
