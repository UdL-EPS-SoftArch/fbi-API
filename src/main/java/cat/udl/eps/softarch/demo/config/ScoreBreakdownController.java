package cat.udl.eps.softarch.demo.config;

import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.ScoreBreakdown;
import cat.udl.eps.softarch.demo.service.ScoreBreakdownService;
import org.springframework.data.rest.webmvc.RepositoryRestController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

/**
 * Read-only sub-resource of a user (US-EST-36): the private breakdown of their subject and global
 * totals. It is computed, not stored, so it is not a Data REST entity. Web security lets only the
 * user themself through (403 for anyone else, administrators included).
 */
@RepositoryRestController
public class ScoreBreakdownController {

    private final UserRepository userRepository;
    private final ScoreBreakdownService scoreBreakdownService;

    public ScoreBreakdownController(UserRepository userRepository, ScoreBreakdownService scoreBreakdownService) {
        this.userRepository = userRepository;
        this.scoreBreakdownService = scoreBreakdownService;
    }

    @GetMapping("/users/{id}/scoreBreakdown")
    public ResponseEntity<ScoreBreakdown> scoreBreakdown(@PathVariable Long id) {
        if (!userRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        }
        return ResponseEntity.ok(scoreBreakdownService.breakdown(id));
    }
}
