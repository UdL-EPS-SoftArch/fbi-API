package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.LeaderboardCorrectionApplication;

public class LeaderboardCorrectionApplicationOperationsImpl implements LeaderboardCorrectionApplicationOperations {
    @Override
    public <S extends LeaderboardCorrectionApplication> S save(S command) {
        // The correction stores the result. Spring Data REST needs an ID for the command response.
        command.setId(command.getCorrectionId());
        return command;
    }
}
