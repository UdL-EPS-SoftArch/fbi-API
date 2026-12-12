package cat.udl.eps.softarch.demo.config;

import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository.AttemptCount;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.core.MethodParameter;
import org.springframework.data.rest.webmvc.PersistentEntityResource;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.PagedModel;
import org.springframework.hateoas.server.core.Relation;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

@ControllerAdvice
public class AdministrativeSubjectTestsAdvice implements ResponseBodyAdvice<Object> {
    private final TestAttemptRepository attempts;

    public AdministrativeSubjectTestsAdvice(TestAttemptRepository attempts) {
        this.attempts = attempts;
    }

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType mediaType,
                                  Class<? extends HttpMessageConverter<?>> converterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        if (!request.getURI().getPath().endsWith("/tests/search/adminBySubject")
                || !(body instanceof PagedModel<?> page)) {
            return body;
        }

        List<PersistentEntityResource> resources = page.getContent().stream()
                .filter(PersistentEntityResource.class::isInstance)
                .map(PersistentEntityResource.class::cast)
                .toList();
        if (resources.isEmpty()) {
            return page;
        }

        List<Long> ids = resources.stream().map(resource -> ((Test) resource.getTarget()).getId()).toList();
        Map<Long, Long> counts = attempts.countByTestIds(ids).stream()
                .collect(Collectors.toMap(AttemptCount::getTestId, AttemptCount::getAttemptCount));

        var rows = resources.stream().map(resource -> {
            Test test = (Test) resource.getTarget();
            String authorName = test.getAuthor() == null ? null : test.getAuthor().getUsername();
            var row = new AdministrativeTestRow(test.getId(), test.getTitle(), test.getTestType(),
                    test.getStatus(), authorName, counts.getOrDefault(test.getId(), 0L));
            return EntityModel.of(row, resource.getRequiredLink("self"));
        }).toList();

        return PagedModel.of(rows, page.getMetadata(), page.getLinks());
    }

    @Relation(itemRelation = "test", collectionRelation = "tests")
    private record AdministrativeTestRow(Long id, String title, Test.TestType testType,
                                         Test.Status status, String authorName, long attemptCount) {
    }
}
