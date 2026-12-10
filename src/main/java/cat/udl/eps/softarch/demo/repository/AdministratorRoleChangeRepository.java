package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.AdministratorRoleChange;
import org.springframework.data.repository.Repository;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

@RepositoryRestResource(path = "administrator-role-changes")
public interface AdministratorRoleChangeRepository
        extends AdministratorRoleChangeOperations, Repository<AdministratorRoleChange, Long> {
}
