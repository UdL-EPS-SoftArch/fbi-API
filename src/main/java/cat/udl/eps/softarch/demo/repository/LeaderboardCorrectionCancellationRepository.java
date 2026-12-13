package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.LeaderboardCorrectionCancellation;
import org.springframework.data.repository.Repository;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

@RepositoryRestResource(path = "leaderboard-correction-cancellations")
public interface LeaderboardCorrectionCancellationRepository
        extends LeaderboardCorrectionCancellationOperations, Repository<LeaderboardCorrectionCancellation, Long> {
}

interface LeaderboardCorrectionCancellationOperations {
    <S extends LeaderboardCorrectionCancellation> S save(S command);
}
