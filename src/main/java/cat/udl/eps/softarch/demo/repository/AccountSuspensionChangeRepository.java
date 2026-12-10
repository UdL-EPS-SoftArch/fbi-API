package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.AccountSuspensionChange;
import org.springframework.data.repository.Repository;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

@RepositoryRestResource(path = "account-suspension-changes")
public interface AccountSuspensionChangeRepository
        extends AccountSuspensionChangeOperations, Repository<AccountSuspensionChange, Long> {
}
