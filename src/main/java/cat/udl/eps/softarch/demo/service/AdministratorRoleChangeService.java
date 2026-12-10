package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.AdministratorRoleChange;
import cat.udl.eps.softarch.demo.domain.AuditEntry.Action;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdministratorRoleChangeService {
    private final UserRepository users;
    private final AuditLogService audit;

    public AdministratorRoleChangeService(UserRepository users, AuditLogService audit) {
        this.users = users;
        this.audit = audit;
    }

    @Transactional
    public void apply(long actorId, AdministratorRoleChange change) {
        Long targetId = change.getUserId();
        User.Role role = change.getRole();
        if (targetId == null || role == null || !Boolean.TRUE.equals(change.getConfirmed())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A user, role and explicit confirmation are required");
        }
        if (actorId == targetId) {
            throw new AdministrativeAccessDeniedException("Administrators cannot change their own role");
        }

        // Both directions acquire the same locks in the same order. The actor must still be
        // an administrator while these locks are held, so demoting another user leaves one.
        var first = users.findByIdForUpdate(Math.min(actorId, targetId));
        var second = users.findByIdForUpdate(Math.max(actorId, targetId));
        boolean actorFirst = actorId < targetId;
        User actor = (actorFirst ? first : second)
                .filter(user -> user.getRole() == User.Role.ADMIN)
                .orElseThrow(() -> new AdministrativeAccessDeniedException("Only administrators can change roles"));
        User target = (actorFirst ? second : first)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (target.getRole() == role) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The user already has the requested role");
        }
        if (role == User.Role.ADMIN && target.isSuspended()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Reactivate the account before granting the administrator role");
        }

        target.setRole(role);
        if (role == User.Role.ADMIN) {
            audit.record(actor, Action.ADMIN_ROLE_GRANTED, target, "Administrator role granted");
        } else {
            audit.record(actor, Action.ADMIN_ROLE_REVOKED, target, "Administrator role revoked");
        }
    }
}
