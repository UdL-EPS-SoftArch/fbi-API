package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.LeaderboardCorrectionCancellation;

public class LeaderboardCorrectionCancellationOperationsImpl implements LeaderboardCorrectionCancellationOperations {
    @Override
    public <S extends LeaderboardCorrectionCancellation> S save(S command) {
        // The correction stores the result. Spring Data REST needs an ID for the command response.
        command.setId(command.getCorrectionId());
        return command;
    }
}
