package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.AuditEntry.Action;
import cat.udl.eps.softarch.demo.domain.Report;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.ReportRepository;
import cat.udl.eps.softarch.demo.service.AuditLogService;
import cat.udl.eps.softarch.demo.service.RateLimitService;
import org.springframework.data.rest.core.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;

@Component
@RepositoryEventHandler
public class ReportEventHandler {
    final RateLimitService rateLimitService;
    private final AuditLogService audit;
    private final ReportRepository reports;

    public ReportEventHandler(RateLimitService rateLimitService, AuditLogService audit, ReportRepository reports) {
        this.rateLimitService = rateLimitService;
        this.audit = audit;
        this.reports = reports;
    }

    @HandleBeforeCreate
    public void handleReportPreCreate(Report report) {
        User user = (User) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        // Limited per account here, where the reporter is already authenticated.
        rateLimitService.consume("reports", user.getUsername());
        report.setReporter(user);
        report.setStatus(Report.Status.PENDING);
    }

    @HandleBeforeSave
    public void handleReportPreSave(Report report) {
        User user = (User) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (user.getRole() != User.Role.ADMIN) {
            throw new AccessDeniedException("Only administrators can manage reports");
        }
        Report.Status previous = reports.findStoredStatus(report.getId()).orElseThrow();
        if (isClosed(previous) && report.getStatus() != previous) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A closed report cannot change status");
        }
        if (!isClosed(previous) && isClosed(report.getStatus())) {
            report.setResolvedBy(user);
            report.setResolvedAt(Instant.now());
            audit.record(user, Action.REPORT_CLOSED, report,
                    report.getStatus() == Report.Status.RESOLVED ? "Report resolved" : "Report dismissed");
        }
    }

    private boolean isClosed(Report.Status status) {
        return status == Report.Status.RESOLVED || status == Report.Status.DISMISSED;
    }

    @HandleBeforeLinkSave
    @HandleBeforeLinkDelete
    public void handleReportPreLinkChange(Report report, Object linked) {
        CurrentUser.denyRelationChange();
    }

    @HandleBeforeDelete
    public void handleReportPreDelete(Report report) {
        User user = (User) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (user.getRole() != User.Role.ADMIN) {
            throw new AccessDeniedException("Only administrators can delete reports");
        }
    }
}
