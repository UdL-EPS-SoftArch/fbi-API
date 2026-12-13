package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.LeaderboardPeriodClosure;
import org.springframework.data.repository.Repository;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

@RepositoryRestResource(path = "leaderboard-period-closures")
public interface LeaderboardPeriodClosureRepository
        extends LeaderboardPeriodClosureOperations, Repository<LeaderboardPeriodClosure, Long> {
}
