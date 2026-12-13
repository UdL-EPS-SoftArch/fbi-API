package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.AccountSuspensionChange;
import cat.udl.eps.softarch.demo.service.AccountSuspensionService;
import org.springframework.data.rest.core.annotation.HandleBeforeCreate;
import org.springframework.data.rest.core.annotation.RepositoryEventHandler;
import org.springframework.stereotype.Component;

@Component
@RepositoryEventHandler
public class AccountSuspensionChangeEventHandler {
    private final AccountSuspensionService suspensions;

    public AccountSuspensionChangeEventHandler(AccountSuspensionService suspensions) {
        this.suspensions = suspensions;
    }

    @HandleBeforeCreate
    public void changeSuspension(AccountSuspensionChange command) {
        suspensions.apply(CurrentUser.get().getId(), command);
    }
}
