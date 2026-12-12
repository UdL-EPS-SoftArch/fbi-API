package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.LeaderboardCorrection;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;
import org.springframework.data.rest.core.annotation.RestResource;

import java.util.Optional;

@RepositoryRestResource(path = "leaderboard-corrections")
public interface LeaderboardCorrectionRepository extends Repository<LeaderboardCorrection, Long> {
    <S extends LeaderboardCorrection> S save(S correction);

    @RestResource(exported = false)
    Optional<LeaderboardCorrection> findById(Long id);

    @RestResource(exported = false)
    @Query("SELECT c.testId AS testId, c.periodId AS periodId FROM LeaderboardCorrection c WHERE c.id = :id")
    Optional<Target> findTarget(@Param("id") Long id);

    interface Target {
        Long getTestId();
        Long getPeriodId();
    }

    @RestResource(exported = false)
    boolean existsByPeriodIdAndState(Long periodId, LeaderboardCorrection.State state);
}
