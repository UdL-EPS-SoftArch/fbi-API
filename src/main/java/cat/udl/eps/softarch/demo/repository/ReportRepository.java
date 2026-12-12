package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Report;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.domain.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;
import org.springframework.data.rest.core.annotation.RestResource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@RepositoryRestResource
public interface ReportRepository extends CrudRepository<Report, Long>, PagingAndSortingRepository<Report, Long> {

    String OWNERSHIP_CLAUSE =
        "r.reporter.username = ?#{authentication.name} " +
        "OR ?#{hasRole('ADMIN')} = true";

    @Override
    @Query("SELECT r FROM Report r WHERE " + OWNERSHIP_CLAUSE)
    Page<Report> findAll(Pageable pageable);

    @Override
    @Query("SELECT r FROM Report r WHERE r.id = :id AND (" + OWNERSHIP_CLAUSE + ")")
    Optional<Report> findById(@Param("id") Long id);

    @Query("SELECT r FROM Report r WHERE r.reporter = :user AND (" + OWNERSHIP_CLAUSE + ")")
    Page<Report> findByReporter(@Param("user") User reporter, Pageable pageable);

    @RestResource(exported = false)
    @Modifying(flushAutomatically = true)
    @Query("UPDATE Report r SET r.test = :test WHERE r.question.id = :questionId AND r.test IS NULL")
    void setTestForQuestion(@Param("questionId") Long questionId, @Param("test") Test test);

    @RestResource(exported = false)
    @Modifying(flushAutomatically = true)
    @Query("UPDATE Report r SET r.question = NULL WHERE r.question.id = :questionId")
    void detachQuestion(@Param("questionId") Long questionId);

    @RestResource(exported = false)
    @Query("SELECT COUNT(r) > 0 FROM Report r LEFT JOIN r.question q WHERE r.test = :test OR q.test = :test")
    boolean existsAboutTest(@Param("test") Test test);

    /** A pending or in-review report of the user about the test or one of its questions (US-EST-32). */
    @RestResource(exported = false)
    @Query("SELECT COUNT(r) > 0 FROM Report r LEFT JOIN r.question q " +
           "WHERE r.reporter = :reporter AND (r.test = :test OR q.test = :test) " +
           "AND r.status IN ('PENDING', 'IN_REVIEW')")
    boolean existsOpenReportAboutTest(@Param("reporter") User reporter, @Param("test") Test test);

    /** The authenticated user's own reports, newest first (US-EST-43); served with the myReport projection. */
    @Query("SELECT r FROM Report r WHERE r.reporter.username = ?#{authentication.name} " +
           "ORDER BY r.createdAt DESC, r.id DESC")
    Page<Report> findMine(Pageable pageable);

    /**
     * Administrators' queue of reports about tests and questions (US-ADM-20): platform problems are left out,
     * reason and status are optional filters, and rows come grouped by test, newest first within each test.
     * Served with the contentReport projection; WebSecurityConfig keeps it for administrators only.
     */
    @Query("SELECT r FROM Report r JOIN r.test t " +
           "WHERE (:reason IS NULL OR r.reason = :reason) AND (:status IS NULL OR r.status = :status) " +
           "AND ?#{hasRole('ADMIN')} = true " +
           "ORDER BY t.title, t.id, r.createdAt DESC, r.id DESC")
    Page<Report> contentQueue(@Param("reason") String reason, @Param("status") Report.Status status,
                              Pageable pageable);

    @Query("SELECT r FROM Report r WHERE r.status = :status AND (" + OWNERSHIP_CLAUSE + ")")
    Page<Report> findByStatus(@Param("status") Report.Status status, Pageable pageable);

    @RestResource(exported = false)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    @Query("SELECT r.status FROM Report r WHERE r.id = :id")
    Optional<Report.Status> findStoredStatus(@Param("id") Long id);

    @RestResource(exported = false)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    @Query("SELECT r.resolutionComment FROM Report r WHERE r.id = :id")
    Optional<String> findStoredResolutionComment(@Param("id") Long id);
}
