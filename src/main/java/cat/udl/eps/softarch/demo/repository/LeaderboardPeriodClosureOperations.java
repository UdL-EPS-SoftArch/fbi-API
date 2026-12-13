package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.LeaderboardPeriodClosure;

public interface LeaderboardPeriodClosureOperations {
    <S extends LeaderboardPeriodClosure> S save(S closure);
}
