package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Notification;
import cat.udl.eps.softarch.demo.domain.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;
import org.springframework.data.rest.core.annotation.RestResource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

@RepositoryRestResource
public interface NotificationRepository extends CrudRepository<Notification, Long>, PagingAndSortingRepository<Notification, Long> {

    String OWNERSHIP_CLAUSE =
        "n.recipient.username = ?#{authentication.name} " +
        "OR ?#{hasRole('ADMIN')} = true";

    @Override
    @Query("SELECT n FROM Notification n WHERE " + OWNERSHIP_CLAUSE)
    Page<Notification> findAll(Pageable pageable);

    @Override
    @Query("SELECT n FROM Notification n WHERE n.id = :id AND (" + OWNERSHIP_CLAUSE + ")")
    Optional<Notification> findById(@Param("id") Long id);

    @Query("SELECT n FROM Notification n WHERE n.recipient = :user AND (" + OWNERSHIP_CLAUSE + ")")
    Page<Notification> findByRecipient(@Param("user") User recipient, Pageable pageable);

    @Query("SELECT n FROM Notification n WHERE n.recipient = :user AND n.seen = false AND (" + OWNERSHIP_CLAUSE + ")")
    Page<Notification> findUnseenByRecipient(@Param("user") User recipient, Pageable pageable);

    String PERSONAL_INBOX = "SELECT n FROM Notification n WHERE n.recipient.username = ?#{authentication.name}";
    String NEWEST_FIRST = " ORDER BY n.createdAt DESC, n.id DESC";

    @Query(PERSONAL_INBOX + NEWEST_FIRST)
    Page<Notification> findMine(Pageable pageable);

    @Query(PERSONAL_INBOX + " AND n.seen = false" + NEWEST_FIRST)
    Page<Notification> findUnseenMine(Pageable pageable);

    @RestResource(exported = false)
    @Transactional
    @Modifying
    @Query("DELETE FROM Notification n WHERE n.createdAt < :cutoff")
    void deleteExpired(@Param("cutoff") Instant cutoff);

    /** Values as stored in the database (never the entity merged with the request body). */
    interface NotificationSnapshot {
        String getRecipientUsername();

        String getMessage();

        String getTargetUrl();
    }

    @RestResource(exported = false)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    @Query("SELECT r.username AS recipientUsername, n.message AS message, n.targetUrl AS targetUrl " +
           "FROM Notification n LEFT JOIN n.recipient r WHERE n.id = :id")
    Optional<NotificationSnapshot> findSnapshotById(@Param("id") Long id);
}
