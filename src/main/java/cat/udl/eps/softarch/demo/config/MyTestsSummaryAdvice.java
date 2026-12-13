package cat.udl.eps.softarch.demo.config;

import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository.AttemptCount;
import java.time.Instant;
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
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/** Adds an opt-in summary to the already author-scoped Spring Data REST search. */
@ControllerAdvice
public class MyTestsSummaryAdvice implements ResponseBodyAdvice<Object> {
    private final TestAttemptRepository attempts;

    public MyTestsSummaryAdvice(TestAttemptRepository attempts) {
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
        if (!(body instanceof PagedModel<?> page)
                || !request.getURI().getPath().endsWith("/tests/search/myTests")
                || !(request instanceof ServletServerHttpRequest servletRequest)
                || !"true".equals(servletRequest.getServletRequest().getParameter("summary"))) {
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
        Map<Long, Long> counts = attempts.countByTestIdsAndStatusAndAttemptType(
                        ids, TestAttempt.Status.SUBMITTED, TestAttempt.AttemptType.REGULAR).stream()
                .collect(Collectors.toMap(AttemptCount::getTestId, AttemptCount::getAttemptCount));

        var rows = resources.stream().map(resource -> {
            Test test = (Test) resource.getTarget();
            var row = new MyTestRow(test.getTitle(), test.getSubject().getName(), test.getStatus(),
                    test.getIsPublic(), test.getUpdatedAt(), counts.getOrDefault(test.getId(), 0L));
            return EntityModel.of(row, resource.getRequiredLink("self"));
        }).toList();

        return PagedModel.of(rows, page.getMetadata(), page.getLinks());
    }

    @Relation(itemRelation = "test", collectionRelation = "tests")
    private record MyTestRow(String title, String subjectName, Test.Status status, boolean isPublic,
                             Instant updatedAt, long submittedAttemptCount) {
    }
}
