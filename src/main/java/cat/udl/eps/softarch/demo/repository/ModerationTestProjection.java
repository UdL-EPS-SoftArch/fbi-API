package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Test;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.rest.core.config.Projection;

/**
 * A custom test as listed in the administrators' moderation section (US-ADM-19): title, author, subject,
 * visibility, publication date and number of open reports. Use it with ?projection=moderationTest.
 */
@Projection(name = "moderationTest", types = Test.class)
public interface ModerationTestProjection {
    String getTitle();

    Test.Status getStatus();

    Boolean getIsPublic();

    Instant getPublishedAt();

    @Value("#{target.author?.username}")
    String getAuthor();

    @Value("#{target.subject?.name}")
    String getSubject();

    @Value("#{@reportRepository.countOpenAboutTest(target)}")
    long getOpenReports();
}
