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
        AND (:#{#type == null} = true OR t.testType = :#{#type?.getTestType()})
        """;

    enum HistoryType {
        OFFICIAL(Test.TestType.OFFICIAL),
        PRACTICE(Test.TestType.CUSTOM);

        private final Test.TestType testType;

        HistoryType(Test.TestType testType) {
            this.testType = testType;
        }

        public Test.TestType getTestType() {
            return testType;
        }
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

    @Query("SELECT a FROM TestAttempt a WHERE a.test = :test AND (" + OWNERSHIP_CLAUSE + ")")
    Page<TestAttempt> findByTest(@Param("test") Test test, Pageable pageable);

    @RestResource(exported = false)
    long countByUserAndTest(User user, Test test);

    /*
     * Every stored attempt of a test, whatever its status (in progress, submitted or abandoned) or type:
     * deleting the test would destroy them (US-EST-40). Previews are never stored, so they are not counted.
     * Not filtered by ownership: internal use only (TestEventHandler).
     */
    @RestResource(exported = false)
    @Query("SELECT COUNT(a) FROM TestAttempt a WHERE a.test.id = :testId")
    long countByTestId(@Param("testId") Long testId);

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
    @Modifying(flushAutomatically = true)
    @Query("UPDATE TestAttempt a SET a.countsForLeaderboard = true " +
           "WHERE a.status = 'SUBMITTED' AND a.attemptType = 'REGULAR' " +
           "AND a.user.role = 'STUDENT' AND a.test.testType = 'OFFICIAL' " +
           "AND a.test.status = 'PUBLISHED' AND a.test.isPublic = true " +
           "AND (a.countsForLeaderboard = false OR a.countsForLeaderboard IS NULL)")
    void restoreEligibleAttempts();

    /** Eligible submissions in the active period. A period without a start includes legacy results. */
    @RestResource(exported = false)
    @Query("SELECT a FROM TestAttempt a JOIN FETCH a.user u JOIN FETCH a.test t JOIN FETCH t.subject s " +
           "WHERE a.countsForLeaderboard = true AND a.status = 'SUBMITTED' AND a.attemptType = 'REGULAR' " +
           "AND t.testType = 'OFFICIAL' AND t.status = 'PUBLISHED' AND t.isPublic = true AND u.role = 'STUDENT' " +
           "AND NOT EXISTS (SELECT p FROM LeaderboardPeriod p WHERE p.endsAt IS NULL AND p.startsAt IS NOT NULL " +
           "AND (a.submittedAt IS NULL OR a.submittedAt < p.startsAt)) " +
           "ORDER BY u.id, t.id, a.submittedAt, a.id")
    List<TestAttempt> listEligibleForRanking();

    /** Regular submitted attempts of a user on official tests (badge evaluation, 2.4.6). */
    @RestResource(exported = false)
    @Query("SELECT a FROM TestAttempt a JOIN FETCH a.test t " +
           "WHERE a.user.id = :userId AND a.status = 'SUBMITTED' AND a.attemptType = 'REGULAR' " +
           "AND t.testType = 'OFFICIAL'")
    List<TestAttempt> listSubmittedOfficialByUserId(@Param("userId") Long userId);
}
