package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.AuditEntry.Action;
import cat.udl.eps.softarch.demo.domain.Badge;
import cat.udl.eps.softarch.demo.service.AuditLogService;
import org.springframework.data.rest.core.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
@RepositoryEventHandler
public class BadgeEventHandler {
    private final AuditLogService audit;

    public BadgeEventHandler(AuditLogService audit) {
        this.audit = audit;
    }

    @HandleBeforeCreate
    public void handleBadgePreCreate(Badge badge) {
        checkAdmin();
    }

    @HandleBeforeSave
    public void handleBadgePreSave(Badge badge) {
        checkAdmin();
    }

    @HandleBeforeDelete
    public void handleBadgePreDelete(Badge badge) {
        checkAdmin();
    }

    @HandleAfterCreate
    public void auditCreate(Badge badge) {
        audit.record(CurrentUser.get(), Action.BADGE_CREATED, badge, "Badge created");
    }

    @HandleAfterSave
    public void auditUpdate(Badge badge) {
        audit.record(CurrentUser.get(), Action.BADGE_UPDATED, badge, "Badge configuration updated");
    }

    @HandleAfterDelete
    public void auditDelete(Badge badge) {
        audit.record(CurrentUser.get(), Action.BADGE_DELETED, badge, "Badge deleted");
    }

    private void checkAdmin() {
        if (!CurrentUser.isAdmin(CurrentUser.get())) {
            throw new AccessDeniedException("Only administrators can manage badges");
        }
    }
}
