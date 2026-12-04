package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.TestAttempt;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.rest.core.config.Projection;

import java.time.Instant;

@Projection(name = "testHistory", types = TestAttempt.class)
public interface TestHistoryProjection {
    Instant getSubmittedAt();

    @Value("#{target.test.subject.name}")
    String getSubjectName();

    @Value("#{target.test.title}")
    String getTestTitle();

    boolean isPractice();

    Integer getScore();

    Integer getCorrectCount();

    Integer getIncorrectCount();

    @Value("#{target.test.status.name() == 'WITHDRAWN'}")
    boolean isWithdrawn();

    @Value("#{target.test.status.name() != 'WITHDRAWN' && target.countsForLeaderboard == true}")
    boolean getCountsForLeaderboard();
}
