package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Report;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.rest.core.config.Projection;

/**
 * A row of the administrators' platform problem queue (US-ADM-29). The screenshot itself is left out, as it may
 * take several megabytes: it is read from the report when it is opened.
 */
@Projection(name = "platformProblem", types = Report.class)
public interface PlatformProblemProjection {
    Long getId();

    Instant getCreatedAt();

    @Value("#{target.reason}")
    String getCategory();

    String getDescription();

    String getPageUrl();

    @Value("#{target.screenshot != null}")
    boolean isHasScreenshot();

    @Value("#{target.reporter?.username}")
    String getReporter();

    Report.Status getStatus();

    String getResolutionComment();

    @Value("#{@platformIncidents.samePageRecentCount(target)}")
    Long getSamePageRecentCount();
}
