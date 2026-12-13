package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.TestValidation;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import org.springframework.data.rest.core.annotation.HandleBeforeCreate;
import org.springframework.data.rest.core.annotation.RepositoryEventHandler;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;

@Component
@RepositoryEventHandler
public class TestValidationEventHandler {
    private final TestRepository tests;

    public TestValidationEventHandler(TestRepository tests) {
        this.tests = tests;
    }

    @HandleBeforeCreate
    public void validate(TestValidation command) {
        User reviewer = CurrentUser.get();
        if (!CurrentUser.isAdmin(reviewer)) {
            throw new AccessDeniedException("Only administrators can validate official tests");
        }
        if (command.getTest() == null || command.getTest().getId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A test is required");
        }
        // The conditional update locks the test row and checks its state in the same write.
        if (tests.recordValidation(command.getTest().getId(), reviewer.getUsername(), Instant.now()) == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only official drafts can be validated");
        }
    }
}
