package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Report;
import cat.udl.eps.softarch.demo.repository.ReportRepository;
import java.time.Duration;
import org.springframework.stereotype.Service;

/** Helps spot incidents in the platform problem queue (US-ADM-29). */
@Service("platformIncidents")
public class PlatformIncidentService {
    /** Problems about the same page this close in time count as one incident (proposed, see Context-FBI.md). */
    public static final Duration WINDOW = Duration.ofHours(1);

    private final ReportRepository reports;

    public PlatformIncidentService(ReportRepository reports) {
        this.reports = reports;
    }

    /** Platform problems about the same page within the window before or after this one, itself included. */
    public Long samePageRecentCount(Report problem) {
        if (problem.getPageUrl() == null || problem.getCreatedAt() == null) {
            return null;
        }
        return reports.countPlatformProblemsOnPage(problem.getPageUrl(),
                problem.getCreatedAt().minus(WINDOW), problem.getCreatedAt().plus(WINDOW));
    }
}
