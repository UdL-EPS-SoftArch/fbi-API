package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.AccountSuspensionChange;
import cat.udl.eps.softarch.demo.domain.AuditEntry.Action;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.SessionTokenRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccountSuspensionService {
    private final UserRepository users;
    private final SessionTokenRepository sessions;
    private final AuditLogService audit;
    private final ApplicationEventPublisher events;

    public AccountSuspensionService(UserRepository users, SessionTokenRepository sessions, AuditLogService audit,
                                    ApplicationEventPublisher events) {
        this.users = users;
        this.sessions = sessions;
        this.audit = audit;
        this.events = events;
    }

    @Transactional
    public void apply(long actorId, AccountSuspensionChange command) {
        Long targetId = command.getUserId();
        Boolean suspended = command.getSuspended();
        if (targetId == null || suspended == null || !Boolean.TRUE.equals(command.getConfirmed())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A user, suspension status and explicit confirmation are required");
        }
        String reason = command.getReason() == null ? "" : command.getReason().strip();
        if (suspended && reason.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A suspension reason is required");
        }
        if (actorId == targetId) {
            throw new AdministrativeAccessDeniedException("Administrators cannot change their own suspension status");
        }

        // Use the same lock order as role changes so both roles are current and stable during moderation.
        var first = users.findByIdForUpdate(Math.min(actorId, targetId));
        var second = users.findByIdForUpdate(Math.max(actorId, targetId));
        boolean actorFirst = actorId < targetId;
        User actor = (actorFirst ? first : second)
                .filter(user -> user.getRole() == User.Role.ADMIN)
                .orElseThrow(() -> new AdministrativeAccessDeniedException("Only administrators can change suspension status"));
        User target = (actorFirst ? second : first)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (target.getRole() != User.Role.STUDENT) {
            throw new AdministrativeAccessDeniedException("Only student accounts can be suspended or reactivated");
        }
        if (target.isSuspended() == suspended) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The account already has the requested suspension status");
        }

        target.setSuspended(suspended);
        if (suspended) {
            sessions.deleteByUserId(targetId);
            audit.record(actor, Action.ACCOUNT_SUSPENDED, target, reason);
            events.publishEvent(new AccountSuspendedMail(target.getEmail(), reason));
        } else {
            audit.record(actor, Action.ACCOUNT_REACTIVATED, target, reason.isBlank() ? "Account reactivated" : reason);
        }
    }
}
