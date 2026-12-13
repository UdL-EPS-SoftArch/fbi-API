package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.AccountSuspensionChange;

public class AccountSuspensionChangeOperationsImpl implements AccountSuspensionChangeOperations {
    @Override
    public <S extends AccountSuspensionChange> S save(S change) {
        // The user and audit entry hold the result. Spring Data REST needs an ID for the command response.
        change.setId(0L);
        return change;
    }
}
