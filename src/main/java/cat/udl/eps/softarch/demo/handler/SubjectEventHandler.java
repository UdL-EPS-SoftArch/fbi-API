package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.AuditEntry.Action;
import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.repository.LeaderboardRepository;
import cat.udl.eps.softarch.demo.repository.SubjectRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import jakarta.servlet.http.HttpServletRequest;
import cat.udl.eps.softarch.demo.service.AuditLogService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.rest.core.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.Objects;

@Component
@RepositoryEventHandler
public class SubjectEventHandler {
    final SubjectRepository subjectRepository;
    final TestRepository testRepository;
    final LeaderboardRepository leaderboardRepository;
    private final HttpServletRequest request;
    private final AuditLogService audit;

    public SubjectEventHandler(SubjectRepository subjectRepository, TestRepository testRepository,
                               LeaderboardRepository leaderboardRepository, HttpServletRequest request,
                               AuditLogService audit) {
        this.subjectRepository = subjectRepository;
        this.testRepository = testRepository;
        this.leaderboardRepository = leaderboardRepository;
        this.request = request;
        this.audit = audit;
    }
    }

    @HandleBeforeCreate
    public void handleSubjectPreCreate(Subject subject) {
        checkAdmin();
        trimName(subject);
        if (subject.getName() != null && subjectRepository.existsByNameIgnoreCase(subject.getName())) {
            throw nameAlreadyInUse();
        }
    }

    @HandleBeforeSave
    public void handleSubjectPreSave(Subject subject) {
        checkAdmin();
        if (!subject.isActive() && subjectRepository.findStoredActiveById(subject.getId()).orElse(false)) {
            SensitiveActionConfirmation.require(request);
        }
        trimName(subject);
        // The subject itself is excluded, so it can be saved keeping its current name
        if (subject.getName() != null
                && subjectRepository.existsByNameIgnoreCaseAndIdNot(subject.getName(), subject.getId())) {
            throw nameAlreadyInUse();
        }
        Subject stored = subjectRepository.findStoredSubject(subject.getId()).orElseThrow();
        if (!Objects.equals(stored.getName(), subject.getName())
                || !Objects.equals(stored.getDescription(), subject.getDescription())
                || stored.isActive() != subject.isActive()) {
            audit.record(CurrentUser.get(), Action.SUBJECT_UPDATED, subject, "Subject updated");
        }
    }

    // Deleting a subject with content would destroy its tests, results and leaderboards: it has to be archived
    @HandleBeforeDelete
    public void handleSubjectPreDelete(Subject subject) {
        checkAdmin();
        SensitiveActionConfirmation.requireSubjectName(request, subject.getName());
        if (testRepository.existsBySubject(subject) || leaderboardRepository.existsBySubject(subject)) {
            // ResponseStatusException keeps the message (Spring Data REST hides the one of DataIntegrityViolationException)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The subject has tests or results, archive it instead");
        }
    }

    private void checkAdmin() {
        if (!CurrentUser.isAdmin(CurrentUser.get())) {
            throw new AccessDeniedException("Only administrators can manage subjects");
        }
    }

    // Names are stored trimmed, so they can be compared ignoring the surrounding spaces
    private void trimName(Subject subject) {
        if (subject.getName() != null) {
            subject.setName(subject.getName().trim());
        }
    }

    private DataIntegrityViolationException nameAlreadyInUse() {
        return new DataIntegrityViolationException("Subject name already in use");
    }
}
