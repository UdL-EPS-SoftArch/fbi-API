package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.AuditEntry;
import cat.udl.eps.softarch.demo.domain.AuditEntry.Action;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.UriEntity;
import cat.udl.eps.softarch.demo.domain.User;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditLogService {
    private final EntityManager entityManager;
    private final Clock clock;

    public AuditLogService(EntityManager entityManager, Clock clock) {
        this.entityManager = entityManager;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(User actor, Action action, UriEntity<Long> target, String reason) {
        append(actor.getUsername(), action, target.getUri(), reason);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordOfficialTestEdit(User actor, Test test, String reason) {
        if (test.getTestType() == Test.TestType.OFFICIAL) {
            record(actor, Action.TEST_UPDATED, test, reason);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordDenied(String actor, String operation, String reason) {
        append(actor, Action.ACCESS_DENIED, operation, reason);
    }

    private void append(String actor, Action action, String target, String reason) {
        entityManager.persist(new AuditEntry(actor, action, target, clock.instant(), reason));
    }
}
