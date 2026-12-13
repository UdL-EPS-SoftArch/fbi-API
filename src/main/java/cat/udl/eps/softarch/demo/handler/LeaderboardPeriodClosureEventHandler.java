package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.LeaderboardPeriodClosure;
import cat.udl.eps.softarch.demo.service.LeaderboardPeriodService;
import org.springframework.data.rest.core.annotation.HandleBeforeCreate;
import org.springframework.data.rest.core.annotation.RepositoryEventHandler;
import org.springframework.stereotype.Component;

@Component
@RepositoryEventHandler
public class LeaderboardPeriodClosureEventHandler {
    private final LeaderboardPeriodService periods;

    public LeaderboardPeriodClosureEventHandler(LeaderboardPeriodService periods) {
        this.periods = periods;
    }

    @HandleBeforeCreate
    public void closePeriod(LeaderboardPeriodClosure closure) {
        periods.close(CurrentUser.get(), closure.getPeriodId(), closure.getConfirmed(), closure.getConfirmation());
    }
}
