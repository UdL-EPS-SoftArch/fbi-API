package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Report;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.rest.core.config.Projection;

/** A row of "My reports" (US-EST-43): never exposes the reporter or the test author. */
@Projection(name = "myReport", types = Report.class)
public interface MyReportProjection {
    Long getId();

    Instant getCreatedAt();

    /** TEST, QUESTION or PLATFORM. */
    @Value("#{target.question != null ? 'QUESTION' : (target.test != null ? 'TEST' : 'PLATFORM')}")
    String getTarget();

    @Value("#{target.test?.title}")
    String getTestTitle();

    String getReason();

    Report.Status getStatus();
}
