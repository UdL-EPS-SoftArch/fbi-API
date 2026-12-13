package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.LeaderboardPeriodClosure;

public class LeaderboardPeriodClosureOperationsImpl implements LeaderboardPeriodClosureOperations {
    @Override
    public <S extends LeaderboardPeriodClosure> S save(S closure) {
        // The periods hold the result. Spring Data REST needs an ID for the command response.
        closure.setId(0L);
        return closure;
    }
}
