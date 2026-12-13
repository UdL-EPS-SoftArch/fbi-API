package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.rest.core.config.Projection;

/**
 * A test as listed in the public catalog (US-COM-03): title, subject name, type, number of
 * questions, year and, for custom tests, the author's public name (US-EST-13). Use it with ?projection=catalogTest; the self link of each test leads
 * to its public detail page (US-COM-05).
 */
@Projection(name = "catalogTest", types = Test.class)
public interface CatalogTestProjection {
    String getTitle();

    Test.TestType getTestType();

    Integer getYear();

    SubjectExcerpt getSubject();

    @Value("#{@questionRepository.countByTestId(target.id)}")
    long getQuestionCount();

    /** Public name of the author ("Deleted user" once deleted); only shown for custom tests. */
    @Value("#{target.testType.name() == 'CUSTOM' && target.author != null ? target.author.displayName : null}")
    String getAuthorName();

    interface SubjectExcerpt {
        String getName();
    }
}
