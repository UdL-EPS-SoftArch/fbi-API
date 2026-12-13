package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.AdministratorRoleChange;

public class AdministratorRoleChangeOperationsImpl implements AdministratorRoleChangeOperations {
    @Override
    public <S extends AdministratorRoleChange> S save(S change) {
        // The user and audit entry hold the result. Spring Data REST needs an ID for the command response.
        change.setId(0L);
        return change;
    }
}
