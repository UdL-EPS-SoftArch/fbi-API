package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.domain.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;
import org.springframework.data.rest.core.annotation.RestResource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@RepositoryRestResource
public interface TestAttemptRepository extends CrudRepository<TestAttempt, Long>, PagingAndSortingRepository<TestAttempt, Long> {

    String OWNERSHIP_CLAUSE =
        "a.user.username = ?#{authentication.name} " +
        "OR ?#{hasRole('ADMIN')} = true";

    String HISTORY_FILTERS = """
        WHERE a.user.username = ?#{authentication.name} AND a.status = 'SUBMITTED'
        AND (:user IS NULL OR a.user = :user)
        AND (:subject IS NULL OR s = :subject)
        AND (:#{#from == null} = true OR a.submittedAt >= :from)
        AND (:#{#to == null} = true OR a.submittedAt <= :to)
        AND (:#{#type == null} = true
            OR (:#{#type?.name() == 'OFFICIAL'} = true AND t.testType = 'OFFICIAL'
                AND COALESCE(a.officialRetake, false) = false)
            OR (:#{#type?.name() == 'PRACTICE'} = true AND (t.testType = 'CUSTOM' OR a.officialRetake = true)))
        """;

    String STATISTICS_RANGE = "T(cat.udl.eps.softarch.demo.repository.GeneralStatisticsRange).parse(#from, #to)";
    String STATISTICS_START = "CAST(:#{" + STATISTICS_RANGE + ".start()} AS TIMESTAMP WITH TIME ZONE)";
    String STATISTICS_END = "CAST(:#{" + STATISTICS_RANGE + ".endExclusive()} AS TIMESTAMP WITH TIME ZONE)";
    String SUBJECT_STATISTICS_ID = ":#{T(cat.udl.eps.softarch.demo.repository.SubjectStatistics).requireSubjectId(#subject)}";
    String SUBJECT_STATISTICS_START = ":#{" + STATISTICS_RANGE + ".start()}";
    String SUBJECT_STATISTICS_END = ":#{" + STATISTICS_RANGE + ".endExclusive()}";
    String SUBJECT_STATISTICS_ATTEMPTS = """
        FROM TestAttempt a JOIN a.user u JOIN a.test t
        WHERE a.attemptType = 'REGULAR' AND u.role = 'STUDENT' AND t.status = 'PUBLISHED'
        """ + "  AND t.subject.id = " + SUBJECT_STATISTICS_ID + "\n"
            + "  AND a.startedAt >= " + SUBJECT_STATISTICS_START + " AND a.startedAt < " + SUBJECT_STATISTICS_END + "\n";
    // Older attempts can establish that a question was shown through an answer or the recorded order.
    String EVALUATED_QUESTION = """
        student.id IS NOT NULL AND (
            (snapshot.questionId IS NOT NULL AND COALESCE(snapshot.annulled, false) = false)
            OR (COALESCE(submission.gradingSnapshotRecorded, false) = false AND (
                answer.id IS NOT NULL
                OR (submission.questionOrderRecorded = true AND q.id MEMBER OF submission.questionIds)
            ))
        )
        """;
    String PARTICIPATION_RANGE = "T(cat.udl.eps.softarch.demo.repository.GeneralStatisticsRange).parseOptional(#from, #to)";

    enum HistoryType {
        OFFICIAL, PRACTICE
    }

    @Override
    @Query("SELECT a FROM TestAttempt a WHERE " + OWNERSHIP_CLAUSE)
    Page<TestAttempt> findAll(Pageable pageable);

    @Override
    @Query("SELECT a FROM TestAttempt a WHERE a.id = :id AND (" + OWNERSHIP_CLAUSE + ")")
    Optional<TestAttempt> findById(@Param("id") Long id);

    @Query("SELECT a FROM TestAttempt a WHERE a.user = :user AND (" + OWNERSHIP_CLAUSE + ")")
    Page<TestAttempt> findByUser(@Param("user") User user, Pageable pageable);

    @RestResource(path = "myHistory", rel = "myHistory")
    @PreAuthorize("isAuthenticated() and (#user == null or #user.username == authentication.name)")
    @Query(value = """
        SELECT a FROM TestAttempt a JOIN FETCH a.test t JOIN FETCH t.subject s
        """ + HISTORY_FILTERS + """
        ORDER BY a.submittedAt DESC NULLS LAST, a.id DESC
        """, countQuery = """
        SELECT COUNT(a) FROM TestAttempt a JOIN a.test t JOIN t.subject s
        """ + HISTORY_FILTERS)
    Page<TestAttempt> findMyHistory(@Param("user") User user,
                                    @Param("subject") Subject subject,
                                    @Param("from") Instant from,
                                    @Param("to") Instant to,
                                    @Param("type") HistoryType type,
                                    Pageable pageable);

    @RestResource(path = "generalStatistics", rel = "generalStatistics")
    @PreAuthorize("hasRole('ADMIN')")
    @Query(nativeQuery = true, value = """
        SELECT CAST(EXTRACT(EPOCH FROM b.starts_at) / 86400 AS BIGINT),
               CAST(EXTRACT(EPOCH FROM b.ends_at) / 86400 AS BIGINT),
               (SELECT COUNT(*) FROM demo_user u
                WHERE u.role = 'STUDENT' AND u.created_at >= b.starts_at AND u.created_at < b.ends_at),
               COUNT(DISTINCT CASE WHEN a.started_at >= b.active_7_since THEN student.id END),
               COUNT(DISTINCT student.id),
               (SELECT COUNT(*) FROM test t WHERE t.status = 'PUBLISHED' AND t.test_type = 'OFFICIAL'
                AND t.published_at >= b.starts_at AND t.published_at < b.ends_at),
               (SELECT COUNT(*) FROM test t WHERE t.status = 'PUBLISHED' AND t.test_type = 'CUSTOM'
                AND t.published_at >= b.starts_at AND t.published_at < b.ends_at),
               (SELECT STRING_AGG(CONCAT(epoch_day, ':', attempt_count), ',')
                FROM (
                    SELECT CAST(FLOOR(EXTRACT(EPOCH FROM a.started_at) / 86400) AS BIGINT) AS epoch_day,
                           COUNT(*) AS attempt_count
                    FROM test_attempt a JOIN demo_user u ON u.id = a.user_id
                    WHERE a.attempt_type = 'REGULAR' AND u.role = 'STUDENT'
        """ + "              AND a.started_at >= " + STATISTICS_START + " AND a.started_at < " + STATISTICS_END + "\n" + """
                    GROUP BY epoch_day
                ) daily_attempts)
        FROM (
        """ + "    SELECT " + STATISTICS_START + " AS starts_at, " + STATISTICS_END + " AS ends_at,\n"
            + "           CAST(:#{" + STATISTICS_RANGE + ".activeSince(7)} AS TIMESTAMP WITH TIME ZONE) AS active_7_since,\n"
            + "           CAST(:#{" + STATISTICS_RANGE + ".activeSince(30)} AS TIMESTAMP WITH TIME ZONE) AS active_30_since\n" + """
        ) b
        LEFT JOIN test_attempt a ON a.attempt_type = 'REGULAR'
          AND a.started_at >= b.active_30_since AND a.started_at < b.ends_at
        LEFT JOIN demo_user student ON student.id = a.user_id AND student.role = 'STUDENT'
        GROUP BY b.starts_at, b.ends_at, b.active_7_since, b.active_30_since
        """)
    GeneralStatistics findGeneralStatistics(@Param("from") String from, @Param("to") String to);

    @RestResource(path = "subjectStatistics", rel = "subjectStatistics")
    @PreAuthorize("hasRole('ADMIN')")
    @Query("""
        SELECT new cat.udl.eps.softarch.demo.repository.SubjectStatistics(
            (SELECT COUNT(*) FROM Test t
             WHERE t.status = 'PUBLISHED'
        """ + "       AND t.subject.id = " + SUBJECT_STATISTICS_ID + "\n"
            + "       AND t.publishedAt >= " + SUBJECT_STATISTICS_START
            + " AND t.publishedAt < " + SUBJECT_STATISTICS_END + "),\n" + """
            COUNT(*), COUNT(DISTINCT u.id),
            AVG(CASE WHEN a.status = 'SUBMITTED' THEN a.score ELSE NULL END),
            (SELECT CAST(json_arrayagg(json_object('score': s.score, 'count': s.frequency)
                                      ORDER BY s.score) AS String)
             FROM (
                 SELECT a.score AS score, COUNT(*) AS frequency
        """ + SUBJECT_STATISTICS_ATTEMPTS + """
                 AND t.testType = 'OFFICIAL' AND a.status = 'SUBMITTED' AND a.score IS NOT NULL
                 GROUP BY a.score
             ) s))
        """ + SUBJECT_STATISTICS_ATTEMPTS)
    SubjectStatistics findSubjectStatistics(@Param("subject") Subject subject,
                                            @Param("from") String from, @Param("to") String to);

    @RestResource(path = "testStatistics", rel = "testStatistics")
    @PreAuthorize("hasRole('ADMIN')")
    @Query("""
        SELECT new cat.udl.eps.softarch.demo.repository.TestStatistics(
            COUNT(u.id), COUNT(DISTINCT u.id),
            AVG(CASE WHEN u.id IS NOT NULL AND a.status = 'SUBMITTED' THEN a.score ELSE NULL END),
            MIN(CASE WHEN u.id IS NOT NULL AND a.status = 'SUBMITTED' THEN a.score ELSE NULL END),
            MAX(CASE WHEN u.id IS NOT NULL AND a.status = 'SUBMITTED' THEN a.score ELSE NULL END),
            (SELECT CAST(json_arrayagg(json_object('questionId': counts.questionId,
                         'evaluated': counts.evaluated, 'correct': counts.correct)
                         ORDER BY counts.questionOrder, counts.questionId) AS String)
             FROM (
                 SELECT q.id AS questionId, q.orderIndex AS questionOrder,
                        COUNT(CASE WHEN
        """ + EVALUATED_QUESTION + """
                        THEN 1 ELSE NULL END) AS evaluated,
                        COUNT(CASE WHEN (
        """ + EVALUATED_QUESTION + """
                        ) AND COALESCE(answer.isCorrect,
                            COALESCE(fk(answer.selectedOption), snapshot.selectedOptionId) = snapshot.correctOptionId,
                            false) = true THEN 1 ELSE NULL END) AS correct
                 FROM Question q
                 LEFT JOIN TestAttempt submission ON submission.test = q.test
                     AND submission.status = 'SUBMITTED' AND submission.attemptType = 'REGULAR'
                 LEFT JOIN submission.user student ON student.role = 'STUDENT'
                 LEFT JOIN submission.gradingQuestions snapshot ON snapshot.questionId = q.id
                 LEFT JOIN AnswerAttempt answer ON answer.attempt = submission AND answer.question = q
                 WHERE q.test = :test
                 GROUP BY q.id, q.orderIndex
             ) counts))
        FROM Test t
        LEFT JOIN TestAttempt a ON a.test = t AND a.attemptType = 'REGULAR'
        LEFT JOIN a.user u ON u.role = 'STUDENT'
        WHERE t = :test AND t.status = 'PUBLISHED'
        GROUP BY t.id
        """)
    Optional<TestStatistics> findTestStatistics(@Param("test") Test test);

    // Aggregate the rows into one result so Spring Data REST can expose the ranking as a single resource.
    @RestResource(path = "studentParticipation", rel = "studentParticipation")
    @PreAuthorize("hasRole('ADMIN')")
    @Query("""
        SELECT new cat.udl.eps.softarch.demo.repository.StudentParticipation(
            CAST(json_arrayagg(json_object('testId': ranked.testId, 'title': ranked.title,
                'attempts': ranked.attempts, 'uniqueStudents': ranked.uniqueStudents)) AS String),
            CAST(:#{T(cat.udl.eps.softarch.demo.repository.StudentParticipation).byUniqueStudents(#orderBy)} AS Boolean),
            CAST(:#{T(cat.udl.eps.softarch.demo.repository.StudentParticipation).ascending(#direction)} AS Boolean))
        FROM (
            SELECT t.id AS testId, t.title AS title, COUNT(u.id) AS attempts,
                   COUNT(DISTINCT u.id) AS uniqueStudents
            FROM Test t
            LEFT JOIN TestAttempt a ON a.test = t AND a.attemptType = 'REGULAR'
                AND (:#{#from == null && #to == null} = true OR (
        """ + "      a.startedAt >= :#{" + PARTICIPATION_RANGE + "?.start()} "
            + "AND a.startedAt < :#{" + PARTICIPATION_RANGE + "?.endExclusive()}))\n" + """
            LEFT JOIN a.user u ON u.role = 'STUDENT'
            WHERE t.status = 'PUBLISHED'
                AND (:subject IS NULL OR t.subject = :subject)
                AND (:type IS NULL OR t.testType = :type)
            GROUP BY t.id, t.title
        ) ranked
        """)
    StudentParticipation findStudentParticipation(@Param("subject") Subject subject,
                                                  @Param("type") Test.TestType type,
                                                  @Param("from") String from, @Param("to") String to,
                                                  @Param("orderBy") String orderBy,
                                                  @Param("direction") String direction);

    /**
     * Personal best and submitted attempts per test of the authenticated user (US-EST-35), optionally for one
     * test. The leaderboard score is that of the first attempt the leaderboard uses (see LeaderboardService).
     */
    @RestResource(path = "myProgress", rel = "myProgress")
    @PreAuthorize("isAuthenticated()")
    @Query("""
        SELECT new cat.udl.eps.softarch.demo.repository.MyProgress(
            CAST(json_arrayagg(json_object('testId': p.testId, 'title': p.title, 'testType': p.testType,
                'attempts': p.attempts, 'best': p.best, 'leaderboard': p.leaderboard)) AS String))
        FROM (
            SELECT t.id AS testId, t.title AS title, CAST(t.testType AS String) AS testType,
                   COUNT(a.id) AS attempts, MAX(a.score) AS best,
                   (SELECT first.score FROM TestAttempt first
                    WHERE first.test.id = t.id AND first.user.username = ?#{authentication.name}
                      AND first.countsForLeaderboard = true AND first.status = 'SUBMITTED'
                      AND first.attemptType = 'REGULAR' AND first.test.status = 'PUBLISHED'
                      AND COALESCE(first.officialRetake, false) = false
                      AND first.test.isPublic = true
                      AND NOT EXISTS (SELECT period FROM LeaderboardPeriod period
                                      WHERE period.endsAt IS NULL AND period.startsAt IS NOT NULL
                                        AND (first.submittedAt IS NULL OR first.submittedAt < period.startsAt))
                    ORDER BY first.submittedAt, first.id
                    FETCH FIRST 1 ROW ONLY) AS leaderboard
            FROM TestAttempt a JOIN a.test t
            WHERE a.user.username = ?#{authentication.name} AND a.status = 'SUBMITTED'
                AND (:test IS NULL OR t = :test)
            GROUP BY t.id, t.title, t.testType
        ) p
        """)
    MyProgress findMyProgress(@Param("test") Test test);

    @Query("SELECT a FROM TestAttempt a WHERE a.test = :test AND (" + OWNERSHIP_CLAUSE + ")")
    Page<TestAttempt> findByTest(@Param("test") Test test, Pageable pageable);

    @RestResource(exported = false)
    long countByUserAndTest(User user, Test test);

    @RestResource(exported = false)
    @Query("""
        SELECT COUNT(a) > 0 FROM TestAttempt a
        WHERE a.user.id = :userId AND a.test.id = :testId
          AND a.attemptType = 'REGULAR' AND a.status = 'IN_PROGRESS'
        """)
    boolean hasOpenRegularAttempt(@Param("userId") Long userId, @Param("testId") Long testId);

    interface ExpiringAttempt {
        Long getId();
        Long getTestId();
    }

    String EXPIRED_REGULAR_ATTEMPTS = """
        FROM TestAttempt a
        WHERE a.attemptType = 'REGULAR' AND a.status = 'IN_PROGRESS' AND a.startedAt <= :cutoff
        """;

    @RestResource(exported = false)
    @Query("SELECT a.id AS id, a.test.id AS testId " + EXPIRED_REGULAR_ATTEMPTS + " ORDER BY a.startedAt, a.id")
    List<ExpiringAttempt> findExpiringAttempts(@Param("cutoff") Instant cutoff);

    @RestResource(exported = false)
    @Query("SELECT a " + EXPIRED_REGULAR_ATTEMPTS + " AND a.id = :id")
    Optional<TestAttempt> findExpiredAttempt(@Param("id") Long id, @Param("cutoff") Instant cutoff);

    @RestResource(exported = false)
    @Query("""
        SELECT COUNT(a) > 0 FROM TestAttempt a
        WHERE a.user.id = :userId AND a.test.id = :testId
          AND a.status = 'SUBMITTED' AND a.attemptType = 'REGULAR'
          AND (:excludedId IS NULL OR a.id <> :excludedId)
        """)
    boolean hasOfficialSubmission(@Param("userId") Long userId, @Param("testId") Long testId,
                                  @Param("excludedId") Long excludedId);

    /** Attempts of any user, type and status: a test with at least one cannot be deleted (US-EST-09). */
    @RestResource(exported = false)
    long countByTest(Test test);

    /** Attempts other than an administrator's validation: the ones that stop a test from being deleted (US-ADM-11). */
    @RestResource(exported = false)
    long countByTestAndAttemptTypeNot(Test test, TestAttempt.AttemptType attemptType);

    @RestResource(exported = false)
    List<TestAttempt> findByTest(Test test);

    @RestResource(exported = false)
    long countByTestIdAndStatusAndAttemptType(Long testId, TestAttempt.Status status, TestAttempt.AttemptType type);

    @RestResource(exported = false)
    @Query("""
        SELECT COUNT(a) > 0 FROM TestAttempt a
        LEFT JOIN a.gradingQuestions snapshot ON snapshot.questionId = :questionId
        LEFT JOIN AnswerAttempt answer ON answer.attempt = a AND answer.question.id = :questionId
        WHERE a.test.id = :testId AND a.status = 'SUBMITTED' AND a.attemptType = 'REGULAR'
          AND COALESCE(a.officialRetake, false) = false
          AND ((snapshot.questionId IS NOT NULL AND COALESCE(snapshot.annulled, false) = false
                AND (snapshot.correctOptionId IS NULL OR snapshot.correctOptionId <> :optionId)
                AND (COALESCE(answer.selectedOption.id, snapshot.selectedOptionId) = :optionId
                  OR COALESCE(answer.selectedOption.id, snapshot.selectedOptionId) = snapshot.correctOptionId))
            OR (COALESCE(a.gradingSnapshotRecorded, false) = false AND answer.selectedOption IS NOT NULL))
        """)
    boolean hasResultsAffectedByAnswerKey(@Param("testId") Long testId, @Param("questionId") Long questionId,
                                          @Param("optionId") Long optionId);

    @RestResource(exported = false)
    @Query("SELECT a.test.id AS testId, COUNT(a) AS attemptCount FROM TestAttempt a "
            + "WHERE a.test.id IN :testIds GROUP BY a.test.id")
    List<AttemptCount> countByTestIds(@Param("testIds") List<Long> testIds);

    @RestResource(exported = false)
    @Query("""
        SELECT a.test.id AS testId, COUNT(a) AS attemptCount FROM TestAttempt a
        WHERE a.test.id IN :testIds AND a.status = :status AND a.attemptType = :attemptType
        GROUP BY a.test.id
        """)
    List<AttemptCount> countByTestIdsAndStatusAndAttemptType(@Param("testIds") List<Long> testIds,
                                                           @Param("status") TestAttempt.Status status,
                                                           @Param("attemptType") TestAttempt.AttemptType attemptType);

    interface AttemptCount {
        Long getTestId();
        long getAttemptCount();
    }

    /** Whether the test has results that can count in a leaderboard (US-ADM-09). */
    @RestResource(exported = false)
    @Query("SELECT COUNT(a) > 0 FROM TestAttempt a " +
           "WHERE a.test.id = :testId AND a.status = 'SUBMITTED' AND a.attemptType = 'REGULAR'")
    boolean hasRecordedResults(@Param("testId") Long testId);

    /** Values as stored in the database (never the entity merged with the request body). */
    interface AttemptSnapshot {
        String getOwnerUsername();

        TestAttempt.Status getStatus();

        TestAttempt.AttemptType getAttemptType();

        Long getTestId();
    }

    @RestResource(exported = false)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    @Query("SELECT u.username AS ownerUsername, a.status AS status, a.attemptType AS attemptType, t.id AS testId " +
           "FROM TestAttempt a LEFT JOIN a.user u LEFT JOIN a.test t WHERE a.id = :id")
    Optional<AttemptSnapshot> findSnapshotById(@Param("id") Long id);

    @RestResource(exported = false)
    @Query("SELECT a FROM TestAttempt a WHERE a.test.id = :testId AND a.status = 'SUBMITTED'")
    List<TestAttempt> listSubmittedByTestId(@Param("testId") Long testId);

    @RestResource(exported = false)
    @Modifying
    @Query("""
        UPDATE TestAttempt a SET a.officialRetake = true
        WHERE a.attemptType = 'REGULAR' AND a.test.testType = 'OFFICIAL'
          AND a.officialRetake IS NULL AND a.status IN ('SUBMITTED', 'IN_PROGRESS')
          AND EXISTS (
              SELECT 1 FROM TestAttempt earlier
              WHERE earlier.user = a.user AND earlier.test = a.test AND earlier.id <> a.id
                AND earlier.status = 'SUBMITTED' AND earlier.attemptType = 'REGULAR'
                AND COALESCE(earlier.officialRetake, false) = false
                AND (a.status = 'IN_PROGRESS' OR earlier.submittedAt < a.submittedAt
                     OR (earlier.submittedAt IS NULL AND a.submittedAt IS NOT NULL)
                     OR (earlier.submittedAt IS NOT DISTINCT FROM a.submittedAt AND earlier.id < a.id)))
        """)
    int classifyExistingOfficialRetakes();

    @RestResource(exported = false)
    @Modifying(flushAutomatically = true)
    @Query("UPDATE TestAttempt a SET a.countsForLeaderboard = true " +
           "WHERE a.status = 'SUBMITTED' AND a.attemptType = 'REGULAR' " +
           "AND a.user.role = 'STUDENT' AND a.test.testType = 'OFFICIAL' " +
           "AND a.test.status = 'PUBLISHED' AND a.test.isPublic = true " +
           "AND COALESCE(a.officialRetake, false) = false " +
           "AND (a.countsForLeaderboard = false OR a.countsForLeaderboard IS NULL)")
    void restoreEligibleAttempts();

    /** Submissions made in the active period. A period without a start includes legacy results. */
    String IN_ACTIVE_PERIOD =
           "NOT EXISTS (SELECT p FROM LeaderboardPeriod p WHERE p.endsAt IS NULL AND p.startsAt IS NOT NULL " +
           "AND (a.submittedAt IS NULL OR a.submittedAt < p.startsAt)) ";

    /** Submissions that count for the rankings; shared by the leaderboards and the score breakdown. */
    String ELIGIBLE_FOR_RANKING =
           "SELECT a FROM TestAttempt a JOIN FETCH a.user u JOIN FETCH a.test t JOIN FETCH t.subject s " +
           "WHERE a.countsForLeaderboard = true AND a.status = 'SUBMITTED' AND a.attemptType = 'REGULAR' " +
           "AND t.testType = 'OFFICIAL' AND t.status = 'PUBLISHED' AND t.isPublic = true AND u.role = 'STUDENT' " +
           "AND COALESCE(a.officialRetake, false) = false " +
           "AND " + IN_ACTIVE_PERIOD;

    /** Eligible submissions in the active period. */
    @RestResource(exported = false)
    @Query(ELIGIBLE_FOR_RANKING + "ORDER BY u.id, t.id, a.submittedAt, a.id")
    List<TestAttempt> listEligibleForRanking();

    /** The same eligible submissions, restricted to one user (score breakdown, US-EST-36). */
    @RestResource(exported = false)
    @Query(ELIGIBLE_FOR_RANKING + "AND u.id = :userId ORDER BY u.id, t.id, a.submittedAt, a.id")
    List<TestAttempt> listEligibleForRankingByUserId(@Param("userId") Long userId);

    /** Withdrawn official tests the user submitted in the active period: listed as not counting (US-EST-36). */
    @RestResource(exported = false)
    @Query("SELECT DISTINCT t FROM TestAttempt a JOIN a.test t JOIN FETCH t.subject " +
           "WHERE a.user.id = :userId AND a.status = 'SUBMITTED' AND a.attemptType = 'REGULAR' " +
           "AND t.testType = 'OFFICIAL' AND t.status = 'WITHDRAWN' " +
           "AND COALESCE(a.officialRetake, false) = false AND " + IN_ACTIVE_PERIOD)
    List<Test> listWithdrawnOfficialTestsSubmittedBy(@Param("userId") Long userId);

    @RestResource(exported = false)
    @Query("""
        SELECT a FROM TestAttempt a JOIN FETCH a.user u JOIN FETCH a.test t JOIN FETCH t.subject
        WHERE t.id = :testId AND a.status = 'SUBMITTED' AND a.attemptType = 'REGULAR'
          AND COALESCE(a.officialRetake, false) = false
          AND EXISTS (SELECT p FROM LeaderboardPeriod p WHERE p.id = :periodId
            AND (p.startsAt IS NULL OR a.submittedAt >= p.startsAt)
            AND (p.endsAt IS NULL OR a.submittedAt IS NULL OR a.submittedAt < p.endsAt))
        ORDER BY u.id, a.submittedAt, a.id
        """)
    List<TestAttempt> listCorrectionAttempts(@Param("testId") Long testId, @Param("periodId") Long periodId);

    // Reconstruct older closed periods from their original eligibility flags.
    @RestResource(exported = false)
    @Query("""
        SELECT a FROM TestAttempt a JOIN FETCH a.user u JOIN FETCH a.test t JOIN FETCH t.subject
        WHERE a.countsForLeaderboard = true AND a.status = 'SUBMITTED' AND a.attemptType = 'REGULAR'
          AND t.testType = 'OFFICIAL' AND t.status = 'PUBLISHED' AND t.isPublic = true AND u.role = 'STUDENT'
          AND EXISTS (SELECT p FROM LeaderboardPeriod p WHERE p.id = :periodId
            AND (p.startsAt IS NULL OR a.submittedAt >= p.startsAt)
            AND (a.submittedAt IS NULL OR a.submittedAt < p.endsAt))
        ORDER BY u.id, t.id, a.submittedAt, a.id
        """)
    List<TestAttempt> listLegacyRankingAttempts(@Param("periodId") Long periodId);

    @RestResource(exported = false)
    @Query("""
        SELECT a FROM TestAttempt a JOIN FETCH a.user u JOIN FETCH a.test t JOIN FETCH t.subject
        WHERE a.id IN (SELECT frozenId FROM LeaderboardPeriod p JOIN p.rankingAttemptIds frozenId
                       WHERE p.id = :periodId)
        ORDER BY u.id, t.id, a.submittedAt, a.id
        """)
    List<TestAttempt> listFrozenRankingAttempts(@Param("periodId") Long periodId);

    /** First submitted attempts of a user on official tests (badge evaluation, 2.4.6). */
    @RestResource(exported = false)
    @Query("SELECT a FROM TestAttempt a JOIN FETCH a.test t " +
           "WHERE a.user.id = :userId AND a.status = 'SUBMITTED' AND a.attemptType = 'REGULAR' " +
           "AND t.testType = 'OFFICIAL' AND COALESCE(a.officialRetake, false) = false")
    List<TestAttempt> listSubmittedOfficialByUserId(@Param("userId") Long userId);
}
