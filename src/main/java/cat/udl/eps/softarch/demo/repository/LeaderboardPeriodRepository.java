package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.LeaderboardPeriod;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;
import org.springframework.data.rest.core.annotation.RestResource;

@RepositoryRestResource
public interface LeaderboardPeriodRepository extends CrudRepository<LeaderboardPeriod, Long> {
    @RestResource(exported = false)
    Optional<LeaderboardPeriod> findByEndsAtIsNull();

    @RestResource(exported = false)
    @Query("SELECT p.id FROM LeaderboardPeriod p WHERE p.endsAt IS NULL")
    Optional<Long> findActiveId();

    @RestResource(exported = false)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM LeaderboardPeriod p WHERE p.id = :id")
    Optional<LeaderboardPeriod> findByIdForUpdate(@Param("id") Long id);

    @Override
    @RestResource(exported = false)
    <S extends LeaderboardPeriod> S save(S period);

    @Override
    @RestResource(exported = false)
    void deleteById(Long id);

    @Override
    @RestResource(exported = false)
    void delete(LeaderboardPeriod period);
}
