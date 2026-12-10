package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.Leaderboard;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.LeaderboardRepository;
import org.springframework.data.rest.core.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;

// Leaderboard entries are derived data, normally recalculated by the server, not edited by hand
@Component
@RepositoryEventHandler
public class LeaderboardEventHandler {
    final LeaderboardRepository leaderboardRepository;

    public LeaderboardEventHandler(LeaderboardRepository leaderboardRepository) {
        this.leaderboardRepository = leaderboardRepository;
    }

    @HandleBeforeCreate
    public void handleLeaderboardPreCreate(Leaderboard leaderboard) {
        checkAdmin();
        checkActiveEntry(leaderboard);
        leaderboard.setCalculatedAt(Instant.now());
    }

    @HandleBeforeSave
    public void handleLeaderboardPreSave(Leaderboard leaderboard) {
        checkAdmin();
        checkActiveEntry(leaderboard);
        leaderboard.setCalculatedAt(Instant.now());
    }

    @HandleBeforeDelete
    public void handleLeaderboardPreDelete(Leaderboard leaderboard) {
        checkAdmin();
        checkActiveEntry(leaderboard);
    }

    private void checkActiveEntry(Leaderboard leaderboard) {
        if (leaderboard.getPeriod() != null
                || (leaderboard.getId() != null && leaderboardRepository.isArchived(leaderboard.getId()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Archived leaderboard entries cannot be changed");
        }
    }

    private void checkAdmin() {
        User user = (User) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (user.getRole() != User.Role.ADMIN) {
            throw new AccessDeniedException("Only administrators can manage leaderboards");
        }
    }
}
