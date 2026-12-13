package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Leaderboard;
import cat.udl.eps.softarch.demo.domain.LeaderboardPeriod;
import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.User;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.rest.core.annotation.RestResource;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

// Leaderboards are public: anyone can read them, only admins modify them (see LeaderboardEventHandler)
@RepositoryRestResource
public interface LeaderboardRepository extends CrudRepository<Leaderboard, Long>, PagingAndSortingRepository<Leaderboard, Long> {

    String PERIOD_FILTER = """
        ((:period IS NULL AND l.period IS NULL)
         OR (:period IS NOT NULL AND (l.period.id = :period
             OR (l.period IS NULL AND EXISTS (
                 SELECT p FROM LeaderboardPeriod p WHERE p.id = :period AND p.endsAt IS NULL)))))
        """;

    @Override
    @Query("SELECT l FROM Leaderboard l WHERE l.period IS NULL AND l.user.role = 'STUDENT' AND (l.user.leaderboardAnonymous IS NULL OR l.user.leaderboardAnonymous = false)")
    Page<Leaderboard> findAll(Pageable pageable);

    @Override
    @Query("SELECT l FROM Leaderboard l WHERE l.id = :id AND l.user.role = 'STUDENT' AND (l.user.leaderboardAnonymous IS NULL OR l.user.leaderboardAnonymous = false)")
    Optional<Leaderboard> findById(@Param("id") Long id);

    @RestResource(exported = false)
    @Query("SELECT l FROM Leaderboard l WHERE l.period IS NULL")
    List<Leaderboard> listAllForRecalculation();

    @RestResource(exported = false)
    @Query("SELECT l FROM Leaderboard l JOIN FETCH l.user LEFT JOIN FETCH l.subject WHERE l.period = :period")
    List<Leaderboard> listArchivedEntries(@Param("period") LeaderboardPeriod period);

    @RestResource(exported = false)
    @Modifying(flushAutomatically = true)
    @Query("UPDATE Leaderboard l SET l.period = :period, l.version = l.version + 1 WHERE l.period IS NULL")
    void archiveActiveEntries(@Param("period") LeaderboardPeriod period);

    @RestResource(exported = false)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    @Query("SELECT COUNT(l) > 0 FROM Leaderboard l WHERE l.id = :id AND l.period IS NOT NULL")
    boolean isArchived(@Param("id") Long id);

    @Query("SELECT l FROM Leaderboard l WHERE l.leaderboardType = :type AND l.user.role = 'STUDENT' AND "
           + PERIOD_FILTER + " ORDER BY l.rank ASC, l.user.username ASC")
    Page<Leaderboard> findByLeaderboardTypeOrderByRankAsc(@Param("type") Leaderboard.LeaderboardType type, @Param("period") Long period, Pageable pageable);

    @RestResource(path = "globalSummary", rel = "globalSummary")
    @Query("SELECT l FROM Leaderboard l JOIN l.user u WHERE l.leaderboardType = 'GLOBAL' " +
           "AND l.period IS NULL AND u.role = 'STUDENT' ORDER BY l.rank ASC, u.username ASC LIMIT 5")
    List<Leaderboard> findGlobalSummary();

    @RestResource(exported = false)
    @Query("SELECT l FROM Leaderboard l WHERE l.period IS NULL AND l.subject = :subject AND l.user.role = 'STUDENT' ORDER BY l.rank ASC, l.user.username ASC")
    List<Leaderboard> findBySubjectOrderByRankAsc(@Param("subject") Subject subject);

    @RestResource(path = "findBySubjectOrderByRankAsc", rel = "findBySubjectOrderByRankAsc")
    @Query("SELECT l FROM Leaderboard l WHERE l.subject = :subject AND l.leaderboardType = 'SUBJECT' " +
           "AND l.user.role = 'STUDENT' AND " + PERIOD_FILTER + " ORDER BY l.rank ASC, l.user.username ASC")
    Page<Leaderboard> findSubjectLeaderboard(@Param("subject") Subject subject, @Param("period") Long period,
                                             Pageable pageable);

    // Internal use only (SubjectEventHandler): does the subject have any leaderboard entry?
    @RestResource(exported = false)
    boolean existsBySubject(Subject subject);

    @Query("SELECT l FROM Leaderboard l " +
           "WHERE l.period IS NULL " +
           "AND l.user = :user " +
           "AND l.user.role = 'STUDENT' " +
           "AND (l.user.anonymousInLeaderboards = false " +
           "OR l.user.anonymousInLeaderboards IS NULL " +
           "OR l.user.username = ?#{authentication.name})")
    List<Leaderboard> findByUser(@Param("user") User user);

    @RestResource(exported = false)
    @Query("""
        SELECT l FROM Leaderboard l LEFT JOIN FETCH l.subject
        WHERE l.user.id = :userId AND l.period IS NULL
          AND COALESCE(l.user.anonymousInLeaderboards, false) = false
          AND COALESCE(l.user.leaderboardAnonymous, false) = false
        ORDER BY l.leaderboardType, l.rank, l.id
        """)
    List<Leaderboard> findPublicPositionsForProfile(@Param("userId") Long userId);
}
