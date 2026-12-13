package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.AuditEntry.Action;
import cat.udl.eps.softarch.demo.domain.Notification;
import cat.udl.eps.softarch.demo.domain.Question;
import cat.udl.eps.softarch.demo.domain.Report;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.NotificationRepository;
import cat.udl.eps.softarch.demo.repository.ReportRepository;
import cat.udl.eps.softarch.demo.service.AuditLogService;
import cat.udl.eps.softarch.demo.service.ProfileAvatar;
import cat.udl.eps.softarch.demo.service.RateLimitService;
import org.springframework.data.rest.core.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Component
@RepositoryEventHandler
public class ReportEventHandler {
    /** Reasons for reporting a test or a question (US-EST-32). */
    static final List<String> CONTENT_REASONS = List.of("INCORRECT", "DUPLICATED", "INAPPROPRIATE", "OTHER");

    /**
     * Permitted status changes (US-ADM-28): PENDING to IN_REVIEW or DISMISSED, IN_REVIEW to RESOLVED or
     * DISMISSED. Resolved and dismissed reports are closed for good.
     */
    static final Map<Report.Status, Set<Report.Status>> ALLOWED_TRANSITIONS = Map.of(
            Report.Status.PENDING, Set.of(Report.Status.IN_REVIEW, Report.Status.DISMISSED),
            Report.Status.IN_REVIEW, Set.of(Report.Status.RESOLVED, Report.Status.DISMISSED));

    /** Categories of a platform problem, a report without a test or question (US-EST-33). */
    static final List<String> PLATFORM_CATEGORIES = List.of("BUG", "ACCOUNT", "OTHER");

    /** Request attribute set by ReportTargetFilter when the new report names a test or a question. */
    public static final String CONTENT_TARGET_REQUESTED = ReportEventHandler.class.getName() + ".contentTarget";

    final RateLimitService rateLimitService;
    private final AuditLogService audit;
    private final ReportRepository reports;
    private final NotificationRepository notifications;

    public ReportEventHandler(RateLimitService rateLimitService, AuditLogService audit, ReportRepository reports,
                              NotificationRepository notifications) {
        this.rateLimitService = rateLimitService;
        this.audit = audit;
        this.reports = reports;
        this.notifications = notifications;
    }

    @HandleBeforeCreate
    public void handleReportPreCreate(Report report) {
        User user = (User) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        // Limited per account here, where the reporter is already authenticated.
        rateLimitService.consume("reports", user.getUsername());
        report.setReporter(user);
        report.setStatus(Report.Status.PENDING);
        report.setResolutionComment(null);
        if (report.getTest() != null || report.getQuestion() != null) {
            checkContentReport(report, user);
        } else if (contentTargetRequested()) {
            // The named test or question is not visible to the reporter, so it is not published
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only published tests can be reported");
        } else {
            checkPlatformProblem(report, user);
        }
    }

    /** Rules for a general platform problem (US-EST-33); see Rate-Limiting.md for the daily limit. */
    private void checkPlatformProblem(Report report, User user) {
        if (!PLATFORM_CATEGORIES.contains(report.getReason())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The category must be one of " + String.join(", ", PLATFORM_CATEGORIES));
        }
        ProfileAvatar.validateImage(report.getScreenshot(), "Screenshot",
                Report.MAX_SCREENSHOT_BYTES, Report.MAX_SCREENSHOT_DATA_URI_LENGTH);
        // Consumed last, so a rejected problem does not use up the daily allowance
        rateLimitService.consume("platform-reports", user.getUsername());
    }

    private static boolean contentTargetRequested() {
        return RequestContextHolder.getRequestAttributes() != null && Boolean.TRUE.equals(
                RequestContextHolder.getRequestAttributes().getAttribute(CONTENT_TARGET_REQUESTED,
                        RequestAttributes.SCOPE_REQUEST));
    }

    /** Rules for a report about a test or one of its questions (US-EST-32). */
    private void checkContentReport(Report report, User user) {
        if (report.getPageUrl() != null || report.getScreenshot() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Only platform problems can include a page URL or a screenshot");
        }
        if (!CONTENT_REASONS.contains(report.getReason())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The reason must be one of " + String.join(", ", CONTENT_REASONS));
        }
        Question question = report.getQuestion();
        if (question != null && report.getTest() == null) {
            report.setTest(question.getTest());
        }
        Test test = report.getTest();
        if (question != null && (question.getTest() == null || !question.getTest().getId().equals(test.getId()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The question does not belong to the reported test");
        }
        if (test.getStatus() != Test.Status.PUBLISHED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only published tests can be reported");
        }
        // Administrators author the official tests and may still report them
        if (test.getTestType() == Test.TestType.CUSTOM && test.getAuthor() != null
                && test.getAuthor().getId().equals(user.getId())) {
            throw new AccessDeniedException("You cannot report your own test");
        }
        if (reports.existsOpenReportAboutTest(user, test)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This test is already reported");
        }
    }

    @HandleBeforeSave
    public void handleReportPreSave(Report report) {
        User user = (User) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (user.getRole() != User.Role.ADMIN) {
            throw new AccessDeniedException("Only administrators can manage reports");
        }
        Report.Status previous = reports.findStoredStatus(report.getId()).orElseThrow();
        Report.Status next = report.getStatus();
        if (isClosed(previous)) {
            // Closing is final: neither the status nor the comment change any more
            boolean sameComment = Objects.equals(report.getResolutionComment(),
                    reports.findStoredResolutionComment(report.getId()).orElse(null));
            if (next != previous || !sameComment) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "A closed report cannot change");
            }
            return;
        }
        if (next != previous && !ALLOWED_TRANSITIONS.getOrDefault(previous, Set.of()).contains(next)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A report cannot move from " + previous + " to " + next);
        }
        if (!isClosed(next)) {
            if (report.getResolutionComment() != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "A comment can only be given when the report is resolved or dismissed");
            }
            return;
        }
        if (report.getResolutionComment() == null || report.getResolutionComment().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A comment is required to resolve or dismiss a report");
        }
        report.setResolvedBy(user);
        report.setResolvedAt(Instant.now());
        audit.record(user, Action.REPORT_CLOSED, report,
                next == Report.Status.RESOLVED ? "Report resolved" : "Report dismissed");
        notifyReporter(report);
    }

    /** Tells the reporter the outcome (US-EST-43); only the reporter is notified, never the test author. */
    private void notifyReporter(Report report) {
        if (report.getReporter() == null) {
            return;
        }
        String outcome = report.getStatus() == Report.Status.RESOLVED ? "resolved" : "dismissed";
        Notification notification = new Notification();
        notification.setRecipient(report.getReporter());
        String message = report.getTest() == null
                ? "Your platform problem report was " + outcome
                : "Your report about \"" + report.getTest().getTitle() + "\" was " + outcome;
        notification.setMessage(message + ": " + report.getResolutionComment());
        notification.setTargetUrl("/my-reports");
        notifications.save(notification);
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
