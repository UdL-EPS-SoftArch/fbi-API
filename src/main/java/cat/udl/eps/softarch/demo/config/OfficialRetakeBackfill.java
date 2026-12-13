package cat.udl.eps.softarch.demo.config;

import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.service.LeaderboardPeriodService;
import cat.udl.eps.softarch.demo.service.LeaderboardService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OfficialRetakeBackfill implements ApplicationRunner {
    private final TestAttemptRepository attempts;
    private final LeaderboardPeriodService periods;
    private final LeaderboardService leaderboards;

    public OfficialRetakeBackfill(TestAttemptRepository attempts, LeaderboardPeriodService periods,
                                  LeaderboardService leaderboards) {
        this.attempts = attempts;
        this.periods = periods;
        this.leaderboards = leaderboards;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        periods.lockActivePeriod();
        if (attempts.classifyExistingOfficialRetakes() > 0) {
            leaderboards.recalculateAll();
        }
    }
}
