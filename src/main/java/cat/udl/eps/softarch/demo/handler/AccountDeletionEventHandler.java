package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.AccountDeletion;
import cat.udl.eps.softarch.demo.service.AccountDeletionService;
import org.springframework.data.rest.core.annotation.HandleBeforeCreate;
import org.springframework.data.rest.core.annotation.RepositoryEventHandler;
import org.springframework.stereotype.Component;

@Component
@RepositoryEventHandler
public class AccountDeletionEventHandler {
    private final AccountDeletionService service;

    public AccountDeletionEventHandler(AccountDeletionService service) {
        this.service = service;
    }

    @HandleBeforeCreate
    public void delete(AccountDeletion command) {
        service.deleteCurrentAccount(command.getPassword());
    }
}
