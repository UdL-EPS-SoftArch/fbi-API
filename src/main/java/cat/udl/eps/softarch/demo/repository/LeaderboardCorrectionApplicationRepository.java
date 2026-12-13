package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.LeaderboardCorrectionApplication;
import org.springframework.data.repository.Repository;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

@RepositoryRestResource(path = "leaderboard-correction-applications")
public interface LeaderboardCorrectionApplicationRepository
        extends LeaderboardCorrectionApplicationOperations, Repository<LeaderboardCorrectionApplication, Long> {
}

interface LeaderboardCorrectionApplicationOperations {
    <S extends LeaderboardCorrectionApplication> S save(S command);
}
