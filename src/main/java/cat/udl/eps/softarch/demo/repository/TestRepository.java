package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.FeaturedTestSelection;
import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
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
public interface TestRepository extends CrudRepository<Test, Long>, PagingAndSortingRepository<Test, Long> {

    String DISCOVERABLE_AUTHOR_CLAUSE =
        "(t.testType <> 'CUSTOM' OR NOT EXISTS (SELECT u.id FROM User u WHERE u = t.author AND u.suspended = true))";

    String PUBLICLY_DISCOVERABLE_TEST =
        "t.status = 'PUBLISHED' AND t.isPublic = true AND " + DISCOVERABLE_AUTHOR_CLAUSE;

    String VISIBILITY_CLAUSE =
        "author.username = ?#{authentication.name} " +
        "OR (t.status = 'PUBLISHED' AND t.isPublic = true AND " + DISCOVERABLE_AUTHOR_CLAUSE + ") " +
        "OR ?#{hasRole('ADMIN')} = true";

    @Override
    @Query("SELECT t FROM Test t LEFT JOIN t.author author WHERE " + VISIBILITY_CLAUSE)
    Page<Test> findAll(Pageable pageable);

    // Direct link (US-COM-05, US-EST-38): a privately published test is also shown to any logged-in
    // user who opens it by id, but it is never listed (only findById uses this extra condition)
    @Override
    @Query("SELECT t FROM Test t LEFT JOIN t.author author WHERE t.id = :id AND (" + VISIBILITY_CLAUSE +
           " OR (t.status = 'PUBLISHED' AND ?#{isAuthenticated()} = true AND " + DISCOVERABLE_AUTHOR_CLAUSE + "))")
    Optional<Test> findById(@Param("id") Long id);

    @Query("SELECT t FROM Test t LEFT JOIN t.author author WHERE t.author = :user AND (" + VISIBILITY_CLAUSE + ")")
    Page<Test> findByAuthor(@Param("user") User author, Pageable pageable);

    @RestResource(path = "myTests", rel = "myTests")
    @Query("""
        SELECT t FROM Test t
        WHERE t.author.username = ?#{authentication.name} AND t.testType = 'CUSTOM'
        AND (:status IS NULL OR t.status = :status)
        """)
    Page<Test> findMyTests(@Param("status") Test.Status status, Pageable pageable);

    @RestResource(exported = false)
    @Query("""
        SELECT t FROM Test t
        WHERE t.author.id = :userId AND t.author.suspended = false
          AND t.testType = 'CUSTOM' AND t.status = 'PUBLISHED' AND t.isPublic = true
        ORDER BY t.publishedAt DESC, t.id DESC
        """)
    List<Test> findPublicCustomTestsForProfile(@Param("userId") Long userId);

    @Query("SELECT t FROM Test t LEFT JOIN t.author author WHERE t.subject = :subject AND (" + VISIBILITY_CLAUSE + ")")
    Page<Test> findBySubject(@Param("subject") Subject subject, Pageable pageable);

    String ADMIN_SUBJECT_TEST_FILTERS = """
        WHERE t.subject = :subject
          AND NOT (t.testType = 'CUSTOM' AND t.status = 'DRAFT')
          AND (:type IS NULL OR t.testType = :type)
          AND (:status IS NULL OR t.status = :status)
        """;

    @RestResource(path = "adminBySubject", rel = "adminBySubject")
    @PreAuthorize("hasRole('ADMIN')")
    @Query(value = "SELECT t FROM Test t LEFT JOIN FETCH t.author " + ADMIN_SUBJECT_TEST_FILTERS
            + " ORDER BY t.id",
           countQuery = "SELECT COUNT(t) FROM Test t " + ADMIN_SUBJECT_TEST_FILTERS)
    Page<Test> findAdminBySubject(@Param("subject") Subject subject,
                                  @Param("type") Test.TestType type,
                                  @Param("status") Test.Status status,
                                  Pageable pageable);

    // US-ADM-14: every official test with its status; sortable by last change (sort=updatedAt,desc)
    @RestResource(path = "officialByStatus", rel = "officialByStatus")
    @PreAuthorize("hasRole('ADMIN')")
    @Query(value = "SELECT t FROM Test t LEFT JOIN FETCH t.author WHERE t.testType = 'OFFICIAL' "
                   + "AND (:status IS NULL OR t.status = :status)",
           countQuery = "SELECT COUNT(t) FROM Test t WHERE t.testType = 'OFFICIAL' "
                        + "AND (:status IS NULL OR t.status = :status)")
    Page<Test> findOfficialByStatus(@Param("status") Test.Status status, Pageable pageable);

    // US-ADM-19: published (public or private) and moderation-withdrawn custom tests, never drafts.
    // Served with the moderationTest projection; sort=publishedAt,desc or any other test field
    String MODERATION_TESTS = "WHERE t.testType = 'CUSTOM' AND t.status IN ('PUBLISHED', 'WITHDRAWN')";

    @RestResource(path = "customForModeration", rel = "customForModeration")
    @PreAuthorize("hasRole('ADMIN')")
    @Query(value = "SELECT t FROM Test t " + MODERATION_TESTS,
           countQuery = "SELECT COUNT(t) FROM Test t " + MODERATION_TESTS)
    Page<Test> findCustomForModeration(Pageable pageable);

    // The most reported first (open reports only), then the newest
    @RestResource(path = "customForModerationByReports", rel = "customForModerationByReports")
    @PreAuthorize("hasRole('ADMIN')")
    @Query(value = "SELECT t FROM Test t LEFT JOIN Report r ON r.test = t AND r.status IN ('PENDING', 'IN_REVIEW') "
                   + MODERATION_TESTS + " GROUP BY t ORDER BY COUNT(r) DESC, t.publishedAt DESC, t.id DESC",
           countQuery = "SELECT COUNT(t) FROM Test t " + MODERATION_TESTS)
    Page<Test> findCustomForModerationByReports(Pageable pageable);

    @Query("SELECT t FROM Test t WHERE t.subject = :subject AND t.status = 'PUBLISHED' AND t.isPublic = true AND "
           + DISCOVERABLE_AUTHOR_CLAUSE)
    Page<Test> findPublicPublishedBySubject(@Param("subject") Subject subject, Pageable pageable);

    @Query("SELECT t FROM Test t LEFT JOIN t.author author WHERE LOWER(t.title) LIKE LOWER(CONCAT('%', :text, '%')) AND (" + VISIBILITY_CLAUSE + ")")
    Page<Test> findByTitleContaining(@Param("text") String text, Pageable pageable);

    /*
     * Catalog search (US-COM-04): published public tests only. Every filter is optional and they
     * are combined with AND; a test matches the tag filter if it has ANY of the selected tags.
     * The keyword is compared without case or accents (see SearchText).
     */
    String CATALOG_FILTERS =
        "t.status = 'PUBLISHED' AND t.isPublic = true " +
        "AND " + DISCOVERABLE_AUTHOR_CLAUSE + " " +
        "AND t.searchTitle LIKE CONCAT('%', :#{T(cat.udl.eps.softarch.demo.domain.SearchText).normalize(#text)}, '%') " +
        "AND (:subject IS NULL OR t.subject = :subject) " +
        "AND (:type IS NULL OR t.testType = :type) " +
        "AND (:difficulty IS NULL OR t.difficulty = :difficulty) " +
        "AND (:#{T(cat.udl.eps.softarch.demo.domain.SearchText).hasTags(#tags)} = false " +
        "     OR EXISTS (SELECT 1 FROM Test tagged JOIN tagged.tags tag WHERE tagged = t " +
        "                AND tag IN :#{T(cat.udl.eps.softarch.demo.domain.SearchText).tagFilter(#tags)}))";

    /** Sorted with the usual "sort" parameter, e.g. sort=publishedAt,desc or sort=title. */
    @RestResource(path = "catalog", rel = "catalog")
    @Query(value = "SELECT t FROM Test t WHERE " + CATALOG_FILTERS,
           countQuery = "SELECT COUNT(t) FROM Test t WHERE " + CATALOG_FILTERS)
    Page<Test> searchCatalog(@Param("text") String text, @Param("subject") Subject subject,
                             @Param("type") Test.TestType type, @Param("difficulty") Test.Difficulty difficulty,
                             @Param("tags") List<String> tags, Pageable pageable);

    /** Most popular first: number of completed (submitted) regular attempts, descending. */
    @RestResource(path = "catalogByPopularity", rel = "catalogByPopularity")
    @Query(value = "SELECT t FROM Test t LEFT JOIN TestAttempt a " +
                   "ON a.test = t AND a.status = 'SUBMITTED' AND a.attemptType = 'REGULAR' " +
                   "WHERE " + CATALOG_FILTERS + " GROUP BY t ORDER BY COUNT(a) DESC, t.id ASC",
           countQuery = "SELECT COUNT(t) FROM Test t WHERE " + CATALOG_FILTERS)
    Page<Test> searchCatalogByPopularity(@Param("text") String text, @Param("subject") Subject subject,
                                         @Param("type") Test.TestType type,
                                         @Param("difficulty") Test.Difficulty difficulty,
                                         @Param("tags") List<String> tags, Pageable pageable);

    // Tests saved before the search title existed (backfilled at startup); internal use only
    @RestResource(exported = false)
    List<Test> findBySearchTitleIsNull();

    @RestResource(exported = false)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Test t WHERE t.id = :id")
    Optional<Test> lockForContentChange(@Param("id") Long id);

    @RestResource(exported = false)
    @Modifying
    @Transactional
    @Query("UPDATE Test t SET t.validatedBy = :reviewer, t.validatedAt = :timestamp " +
           "WHERE t.id = :id AND t.testType = 'OFFICIAL' AND t.status = 'DRAFT'")
    int recordValidation(@Param("id") Long id, @Param("reviewer") String reviewer,
                         @Param("timestamp") Instant timestamp);

    @RestResource(exported = false)
    @Modifying
    @Transactional
    @Query("UPDATE Test t SET t.validatedBy = NULL, t.validatedAt = NULL " +
           "WHERE t.id = :id AND t.validatedAt IS NOT NULL")
    void clearValidation(@Param("id") Long id);

    /** Derived value: only written by the server when the questions of the test change. */
    @RestResource(exported = false)
    @Modifying
    @Transactional
    @Query("UPDATE Test t SET t.maxScore = :maxScore WHERE t.id = :id")
    void updateMaxScore(@Param("id") Long id, @Param("maxScore") Integer maxScore);

    @RestResource(exported = false)
    @Query("SELECT COUNT(t) FROM Test t WHERE t.id IN :ids AND " + PUBLICLY_DISCOVERABLE_TEST)
    long countPubliclyDiscoverableByIdIn(@Param("ids") List<Long> ids);

    @RestResource(path = "featured", rel = "featured")
    @Query("""
           WITH manualSelection AS (
               SELECT t.id AS testId, INDEX(selectedId) AS position
               FROM FeaturedTestSelection selection JOIN selection.testIds selectedId
               JOIN Test t ON t.id = selectedId
               WHERE selection.id = (SELECT MAX(saved.id) FROM FeaturedTestSelection saved)
               AND\s""" + PUBLICLY_DISCOVERABLE_TEST + """
           )
           SELECT t FROM Test t
           LEFT JOIN manualSelection manual ON manual.testId = t.id
           LEFT JOIN TestAttempt a ON a.test = t AND manual.testId IS NULL
               AND a.status = 'SUBMITTED' AND a.attemptType = 'REGULAR'
               AND a.submittedAt >= ?#{T(java.time.Instant).now().minus(30, T(java.time.temporal.ChronoUnit).DAYS)}
               AND a.submittedAt <= ?#{T(java.time.Instant).now()}
           WHERE (manual.testId IS NOT NULL OR (a.id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM manualSelection)))
           AND\s""" + PUBLICLY_DISCOVERABLE_TEST + """
           GROUP BY t, manual.position
           ORDER BY manual.position, COUNT(a) DESC, t.id ASC
           LIMIT\s""" + FeaturedTestSelection.MAX_TESTS)
    List<Test> findFeatured();

    // Not filtered by visibility (counts drafts and private tests too): internal use only (SubjectEventHandler)
    @RestResource(exported = false)
    boolean existsBySubject(Subject subject);

    // Not filtered by visibility: internal use only (the public search is findByTitleContaining)
    @RestResource(exported = false)
    List<Test> findByTitle(String title);

    // Custom tests of an account being deleted (US-EST-48); not filtered: internal use only
    @RestResource(exported = false)
    List<Test> findByAuthorIdAndTestType(Long authorId, Test.TestType testType);

    /** Values as stored in the database (never the entity merged with the request body). */
    interface TestSnapshot {
        String getAuthorUsername();

        Test.Status getStatus();

        Test.TestType getTestType();

        Long getSubjectId();
        Boolean getIsPublic();
        String getModerationReason();
    }

    // REQUIRES_NEW: runs in its own session, so it always sees the committed row and never the
    // entity that Spring Data REST has already merged with the JSON of the current request.
    @RestResource(exported = false)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    @Query("SELECT u.username AS authorUsername, t.status AS status, t.testType AS testType, " +
           "t.isPublic AS isPublic, t.moderationReason AS moderationReason, t.subject.id AS subjectId " +
           "FROM Test t LEFT JOIN t.author u WHERE t.id = :id")
    Optional<TestSnapshot> findSnapshotById(@Param("id") Long id);

    @RestResource(exported = false)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    @Query("SELECT t FROM Test t WHERE t.id = :id")
    Optional<Test> findStoredContent(@Param("id") Long id);
}
