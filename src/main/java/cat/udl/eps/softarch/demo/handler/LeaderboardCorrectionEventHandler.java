package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.LeaderboardCorrection;
import cat.udl.eps.softarch.demo.domain.LeaderboardCorrectionApplication;
import cat.udl.eps.softarch.demo.domain.LeaderboardCorrectionCancellation;
import cat.udl.eps.softarch.demo.service.LeaderboardCorrectionService;
import org.springframework.data.rest.core.annotation.HandleBeforeCreate;
import org.springframework.data.rest.core.annotation.RepositoryEventHandler;
import org.springframework.stereotype.Component;

@Component
@RepositoryEventHandler
public class LeaderboardCorrectionEventHandler {
    private final LeaderboardCorrectionService corrections;

    public LeaderboardCorrectionEventHandler(LeaderboardCorrectionService corrections) {
        this.corrections = corrections;
    }

    @HandleBeforeCreate
    public void preview(LeaderboardCorrection correction) {
        corrections.preview(CurrentUser.get(), correction);
    }

    @HandleBeforeCreate
    public void apply(LeaderboardCorrectionApplication application) {
        corrections.apply(CurrentUser.get(), application.getCorrectionId(), application.getReason());
    }

    @HandleBeforeCreate
    public void cancel(LeaderboardCorrectionCancellation cancellation) {
        corrections.cancel(CurrentUser.get(), cancellation.getCorrectionId());
    }
}
