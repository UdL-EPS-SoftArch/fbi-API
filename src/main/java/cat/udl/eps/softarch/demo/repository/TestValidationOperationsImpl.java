package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.TestValidation;

public class TestValidationOperationsImpl implements TestValidationOperations {
    @Override
    public <S extends TestValidation> S save(S validation) {
        // The review is stored on the test. The command only needs an ID for the 201 response.
        validation.setId(0L);
        return validation;
    }
}
