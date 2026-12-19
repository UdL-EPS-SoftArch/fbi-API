package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.AuditEntry;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;
import org.springframework.data.rest.core.annotation.RestResource;
import org.springframework.security.access.prepost.PreAuthorize;

@RepositoryRestResource(path = "auditEntries", collectionResourceRel = "auditEntries")
@PreAuthorize("hasRole('ADMIN')")
public interface AuditEntryRepository extends Repository<AuditEntry, Long> {
    Optional<AuditEntry> findById(Long id);

    @Query("SELECT entry FROM AuditEntry entry ORDER BY entry.occurredAt DESC, entry.id DESC")
    Page<AuditEntry> findAll(Pageable pageable);

    // US-ADM-14: the publications and withdrawals of one test, oldest first
    @RestResource(path = "statusHistory", rel = "statusHistory")
    @Query("""
            SELECT entry FROM AuditEntry entry
            WHERE entry.target = :target
              AND entry.action IN (cat.udl.eps.softarch.demo.domain.AuditEntry.Action.TEST_PUBLISHED,
                                   cat.udl.eps.softarch.demo.domain.AuditEntry.Action.TEST_WITHDRAWN)
            ORDER BY entry.occurredAt ASC, entry.id ASC
            """)
    Page<AuditEntry> statusHistory(@Param("target") String target, Pageable pageable);

    @RestResource(path = "filter", rel = "filter")
    @Query("""
            SELECT entry FROM AuditEntry entry
            WHERE (:#{#actor == null} = true OR entry.actor = :actor)
              AND (:#{#action == null} = true OR entry.action = :action)
              AND (:#{#from == null} = true OR entry.occurredAt >= :from)
              AND (:#{#to == null} = true OR entry.occurredAt < :to)
            ORDER BY entry.occurredAt DESC, entry.id DESC
            """)
    Page<AuditEntry> filter(@Param("actor") String actor,
                           @Param("action") AuditEntry.Action action,
                           @Param("from") Instant from,
                           @Param("to") Instant to,
                           Pageable pageable);
}
