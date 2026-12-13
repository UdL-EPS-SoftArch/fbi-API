package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Badge;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;
import org.springframework.data.rest.core.annotation.RestResource;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;

// Badges are public: anyone can read them, only admins modify them (see BadgeEventHandler)
@RepositoryRestResource
public interface BadgeRepository extends CrudRepository<Badge, Long>, PagingAndSortingRepository<Badge, Long> {

    List<Badge> findByName(@Param("name") String name);

    List<Badge> findByIsActive(@Param("isActive") Boolean isActive);

    @RestResource(exported = false)
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("SELECT b FROM Badge b WHERE b.isActive = true ORDER BY b.id")
    List<Badge> listActiveForEvaluation();

    @RestResource(path = "myProgress", rel = "myProgress")
    @PreAuthorize("hasRole('STUDENT')")
    @Query("""
        SELECT b FROM Badge b
        WHERE b.isActive = true OR EXISTS (
            SELECT ub.id FROM UserBadge ub
            WHERE ub.badge = b AND ub.user.username = ?#{authentication.name}
        )
        ORDER BY b.name
        """)
    List<Badge> findMyProgress();
}
