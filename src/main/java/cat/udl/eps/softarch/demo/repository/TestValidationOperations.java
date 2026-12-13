package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.TestValidation;

public interface TestValidationOperations {
    <S extends TestValidation> S save(S validation);
}
