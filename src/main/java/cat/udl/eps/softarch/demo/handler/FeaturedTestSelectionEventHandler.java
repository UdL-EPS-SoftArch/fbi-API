package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.FeaturedTestSelection;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import org.springframework.data.rest.core.annotation.HandleBeforeCreate;
import org.springframework.data.rest.core.annotation.RepositoryEventHandler;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
@RepositoryEventHandler
public class FeaturedTestSelectionEventHandler {
    private final TestRepository tests;

    public FeaturedTestSelectionEventHandler(TestRepository tests) {
        this.tests = tests;
    }

    @HandleBeforeCreate
    public void validateSelection(FeaturedTestSelection selection) {
        List<Long> ids = selection.getTestIds();
        if (ids == null || ids.size() > FeaturedTestSelection.MAX_TESTS
                || ids.stream().anyMatch(Objects::isNull) || new HashSet<>(ids).size() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide up to six distinct test IDs");
        }
        if (!ids.isEmpty() && tests.countPubliclyDiscoverableByIdIn(ids) != ids.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Featured tests must be public and published");
        }
    }
}
