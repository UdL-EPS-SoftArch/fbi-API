package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.AuditEntry.Action;
import cat.udl.eps.softarch.demo.domain.Notification;
import cat.udl.eps.softarch.demo.domain.Report;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.NotificationRepository;
import cat.udl.eps.softarch.demo.repository.ReportRepository;
import java.time.Instant;
import org.springframework.stereotype.Service;

/**
 * Closes the open reports about a test an administrator withdraws for moderation (US-ADM-21): each one is
 * marked as resolved with the moderation reason, audited, and its reporter is notified (US-EST-43).
 * It runs in the transaction of the withdrawal.
 */
@Service
public class ModerationReportService {
    private static final int MAX_COMMENT_LENGTH = Report.MAX_RESOLUTION_COMMENT_LENGTH;

    private final ReportRepository reports;
    private final NotificationRepository notifications;
    private final AuditLogService audit;

    public ModerationReportService(ReportRepository reports, NotificationRepository notifications,
                                   AuditLogService audit) {
        this.reports = reports;
        this.notifications = notifications;
        this.audit = audit;
    }

    public void resolveOpenReports(Test test, User administrator) {
        String comment = "The test was withdrawn by moderation: " + test.getModerationReason();
        if (comment.length() > MAX_COMMENT_LENGTH) {
            comment = comment.substring(0, MAX_COMMENT_LENGTH - 3) + "...";
        }
        for (Report report : reports.findOpenAboutTest(test)) {
            report.setStatus(Report.Status.RESOLVED);
            report.setResolvedBy(administrator);
            report.setResolvedAt(Instant.now());
            report.setResolutionComment(comment);
            reports.save(report);
            audit.record(administrator, Action.REPORT_CLOSED, report, "Report resolved by the withdrawal of the test");
            notifyReporter(report, test, comment);
        }
    }

    private void notifyReporter(Report report, Test test, String comment) {
        if (report.getReporter() == null) {
            return;
        }
        Notification notification = new Notification();
        notification.setRecipient(report.getReporter());
        notification.setMessage("Your report about \"" + test.getTitle() + "\" was resolved: " + comment);
        notification.setTargetUrl("/my-reports");
        notifications.save(notification);
    }
}
