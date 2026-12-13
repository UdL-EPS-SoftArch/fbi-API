package cat.udl.eps.softarch.demo.config;

import cat.udl.eps.softarch.demo.domain.Badge;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.UserBadgeRepository;
import cat.udl.eps.softarch.demo.service.BadgeService;
import cat.udl.eps.softarch.demo.service.BadgeService.RequirementMetrics;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.HashSet;
import java.util.Set;
import org.springframework.core.MethodParameter;
import org.springframework.data.rest.webmvc.PersistentEntityResource;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.server.core.Relation;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

@ControllerAdvice
public class BadgeProgressAdvice implements ResponseBodyAdvice<Object> {
    private final BadgeService badgeService;
    private final UserBadgeRepository userBadges;

    public BadgeProgressAdvice(BadgeService badgeService, UserBadgeRepository userBadges) {
        this.badgeService = badgeService;
        this.userBadges = userBadges;
    }

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType contentType,
                                  Class<? extends HttpMessageConverter<?>> converterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        if (!(body instanceof CollectionModel<?> collection)
                || !request.getURI().getPath().endsWith("/badges/search/myProgress")) {
            return body;
        }

        var resources = collection.getContent().stream()
                .filter(PersistentEntityResource.class::isInstance)
                .map(PersistentEntityResource.class::cast)
                .toList();
        if (resources.isEmpty()) {
            return body;
        }

        User student = (User) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        Set<Long> earnedIds = new HashSet<>(userBadges.findOwnedBadgeIds(student.getId()));
        RequirementMetrics metrics = badgeService.measureRequirements(student.getId());
        var progress = resources.stream()
                .map(resource -> {
                    Badge badge = (Badge) resource.getTarget();
                    boolean earned = earnedIds.contains(badge.getId());
                    Long current = earned ? null : metrics.progressFor(badge);
                    return EntityModel.of(new BadgeProgress(badge.getName(), badge.getIconUrl(),
                            badge.getRequirementType(), badge.getRequirementValue(), earned, current),
                            resource.getLinks());
                })
                .toList();
        return CollectionModel.of(progress, collection.getLinks());
    }

    @Relation(itemRelation = "badge", collectionRelation = "badges")
    private record BadgeProgress(String name, String iconUrl, String requirementType, Integer requirementValue,
                                 boolean earned, @JsonInclude(JsonInclude.Include.NON_NULL) Long progress) {}
}
