package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.UserBadge;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.rest.core.config.Projection;

/** A row of "My badges" (US-EST-27): the earned badge with its name, icon and the date it was earned. */
@Projection(name = "myBadge", types = UserBadge.class)
public interface MyBadgeProjection {
    Long getId();

    @Value("#{target.badge.id}")
    Long getBadgeId();

    @Value("#{target.badge.name}")
    String getName();

    @Value("#{target.badge.description}")
    String getDescription();

    @Value("#{target.badge.iconUrl}")
    String getIconUrl();

    Instant getEarnedAt();

    /** Shown on the public profile (US-EST-41). */
    Boolean getIsVisible();

    /** Deactivated badges stay listed for the students who earned them (US-ADM-27). */
    @Value("#{target.badge.isActive}")
    Boolean getBadgeActive();
}
