package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.AuditEntry.Action;
import cat.udl.eps.softarch.demo.domain.Report;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.service.AuditLogService;
import cat.udl.eps.softarch.demo.service.RateLimitService;
import org.springframework.data.rest.core.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
@RepositoryEventHandler
public class ReportEventHandler {
    final RateLimitService rateLimitService;
    private final AuditLogService audit;

    public ReportEventHandler(RateLimitService rateLimitService, AuditLogService audit) {
        this.rateLimitService = rateLimitService;
        this.audit = audit;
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
        if ((report.getStatus() == Report.Status.RESOLVED || report.getStatus() == Report.Status.DISMISSED)
                && report.getResolvedAt() == null) {
            report.setResolvedBy(user);
            report.setResolvedAt(Instant.now());
            audit.record(user, Action.REPORT_CLOSED, report,
                    report.getStatus() == Report.Status.RESOLVED ? "Report resolved" : "Report dismissed");
        }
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
