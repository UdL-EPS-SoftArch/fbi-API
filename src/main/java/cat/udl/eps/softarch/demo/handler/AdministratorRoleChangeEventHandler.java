package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.AdministratorRoleChange;
import cat.udl.eps.softarch.demo.service.AdministratorRoleChangeService;
import org.springframework.data.rest.core.annotation.HandleBeforeCreate;
import org.springframework.data.rest.core.annotation.RepositoryEventHandler;
import org.springframework.stereotype.Component;

@Component
@RepositoryEventHandler
public class AdministratorRoleChangeEventHandler {
    private final AdministratorRoleChangeService changes;

    public AdministratorRoleChangeEventHandler(AdministratorRoleChangeService changes) {
        this.changes = changes;
    }

    @HandleBeforeCreate
    public void changeRole(AdministratorRoleChange change) {
        changes.apply(CurrentUser.get().getId(), change);
    }
}
