package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.AuditEntry.Action;
import cat.udl.eps.softarch.demo.domain.Badge;
import cat.udl.eps.softarch.demo.service.AuditLogService;
import cat.udl.eps.softarch.demo.service.BadgeService.RequirementType;
import java.util.Arrays;
import org.springframework.data.rest.core.RepositoryConstraintViolationException;
import org.springframework.data.rest.core.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.validation.BeanPropertyBindingResult;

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
        validateRequirement(badge);
    }

    @HandleBeforeSave
    public void handleBadgePreSave(Badge badge) {
        checkAdmin();
        validateRequirement(badge);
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

    private void validateRequirement(Badge badge) {
        var errors = new BeanPropertyBindingResult(badge, "badge");
        boolean supportedType = Arrays.stream(RequirementType.values())
                .anyMatch(type -> type.name().equals(badge.getRequirementType()));
        if (!supportedType) {
            errors.rejectValue("requirementType", "unsupported", "Choose a supported official-test requirement type");
        }
        if (badge.getRequirementValue() == null) {
            errors.rejectValue("requirementValue", "required", "A requirement value is required");
        }
        if (errors.hasErrors()) {
            throw new RepositoryConstraintViolationException(errors);
        }
    }
}
