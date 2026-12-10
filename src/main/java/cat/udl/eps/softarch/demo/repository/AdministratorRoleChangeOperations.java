package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.AdministratorRoleChange;

public interface AdministratorRoleChangeOperations {
    <S extends AdministratorRoleChange> S save(S change);
}
