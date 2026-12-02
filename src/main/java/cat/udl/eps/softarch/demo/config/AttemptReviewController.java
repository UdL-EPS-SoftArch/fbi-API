package cat.udl.eps.softarch.demo.config;

import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.service.AttemptReview;
import cat.udl.eps.softarch.demo.service.AttemptReviewService;
import org.springframework.data.rest.webmvc.RepositoryRestController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/**
 * Read-only sub-resource of an attempt (US-EST-44): the question-by-question review, optionally
 * filtered with outcome=CORRECT|INCORRECT|UNANSWERED. The attempt is read through its repository,
 * so only its owner or an administrator can see it; anyone else gets a 404.
 */
@RepositoryRestController
public class AttemptReviewController {

    private final TestAttemptRepository testAttemptRepository;
    private final AttemptReviewService attemptReviewService;

    public AttemptReviewController(TestAttemptRepository testAttemptRepository,
                                   AttemptReviewService attemptReviewService) {
        this.testAttemptRepository = testAttemptRepository;
        this.attemptReviewService = attemptReviewService;
    }

    @GetMapping("/testAttempts/{id}/review")
    public ResponseEntity<AttemptReview> review(@PathVariable Long id,
                                                @RequestParam(required = false) String outcome) {
        TestAttempt attempt = testAttemptRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attempt not found"));
        return ResponseEntity.ok(attemptReviewService.review(attempt, parse(outcome)));
    }

    private AttemptReview.Outcome parse(String outcome) {
        if (outcome == null || outcome.isBlank()) {
            return null;
        }
        try {
            return AttemptReview.Outcome.valueOf(outcome.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "outcome must be CORRECT, INCORRECT or UNANSWERED");
        }
    }
}
