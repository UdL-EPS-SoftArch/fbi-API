package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.AccountDeletion;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;
import org.springframework.data.rest.core.annotation.RestResource;

@RepositoryRestResource(path = "account-deletions")
public interface AccountDeletionRepository extends CrudRepository<AccountDeletion, Long> {
    @Override
    @RestResource(exported = false)
    java.util.Optional<AccountDeletion> findById(Long id);

    @Override
    @RestResource(exported = false)
    Iterable<AccountDeletion> findAll();

    @Override
    @RestResource(exported = false)
    void deleteById(Long id);

    @Override
    @RestResource(exported = false)
    void delete(AccountDeletion entity);
}
