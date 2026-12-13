package cat.udl.eps.softarch.demo.config;

import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import org.springframework.data.rest.webmvc.RepositoryRestController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

@RepositoryRestController
public class CustomTestEditController {
    private final TestRepository tests;
    private final TestAttemptRepository attempts;

    public CustomTestEditController(TestRepository tests, TestAttemptRepository attempts) {
        this.tests = tests;
        this.attempts = attempts;
    }

    @GetMapping("/tests/{id}/customTestEdit")
    public ResponseEntity<EditInformation> customTestEdit(@PathVariable Long id, Authentication viewer) {
        Test test = tests.findById(id)
                .filter(item -> item.getTestType() == Test.TestType.CUSTOM)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Custom test not found"));
        if (test.getStatus() == Test.Status.WITHDRAWN
                || test.getAuthor() == null || !test.getAuthor().getUsername().equals(viewer.getName())) {
            throw new AccessDeniedException("Only the author can edit an available custom test");
        }

        long count = attempts.countByTestIdAndStatusAndAttemptType(
                id, TestAttempt.Status.SUBMITTED, TestAttempt.AttemptType.REGULAR);
        return ResponseEntity.ok(new EditInformation(count));
    }

    public record EditInformation(long submittedAttemptCount) {}
}
