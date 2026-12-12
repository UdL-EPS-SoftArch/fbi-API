package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Report;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.rest.core.config.Projection;

/** A row of the administrators' content report queue (US-ADM-20). */
@Projection(name = "contentReport", types = Report.class)
public interface ContentReportProjection {
    Long getId();

    Instant getCreatedAt();

    @Value("#{target.test.id}")
    Long getTestId();

    @Value("#{target.test.title}")
    String getTestTitle();

    @Value("#{target.question?.id}")
    Long getQuestionId();

    @Value("#{target.question?.questionText}")
    String getQuestionText();

    String getReason();

    String getDescription();

    @Value("#{target.reporter?.username}")
    String getReporter();

    Report.Status getStatus();
}
