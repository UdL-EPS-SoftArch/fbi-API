package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.AccountSuspensionChange;

public interface AccountSuspensionChangeOperations {
    <S extends AccountSuspensionChange> S save(S change);
}
