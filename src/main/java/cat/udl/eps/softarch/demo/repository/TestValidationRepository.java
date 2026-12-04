package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.TestValidation;
import org.springframework.data.repository.Repository;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

@RepositoryRestResource(path = "test-validations")
public interface TestValidationRepository extends TestValidationOperations, Repository<TestValidation, Long> {
}
