package cat.udl.eps.softarch.demo.config;

import cat.udl.eps.softarch.demo.domain.LeaderboardCorrection;
import cat.udl.eps.softarch.demo.domain.Report;
import cat.udl.eps.softarch.demo.repository.AnswerKeyProjection;
import cat.udl.eps.softarch.demo.repository.CatalogTestProjection;
import cat.udl.eps.softarch.demo.repository.ContentReportProjection;
import cat.udl.eps.softarch.demo.repository.FeaturedTestProjection;
import cat.udl.eps.softarch.demo.repository.LeaderboardSummaryProjection;
import cat.udl.eps.softarch.demo.repository.ModerationTestProjection;
import cat.udl.eps.softarch.demo.repository.MyBadgeProjection;
import cat.udl.eps.softarch.demo.repository.MyReportProjection;
import cat.udl.eps.softarch.demo.repository.PlatformProblemProjection;
import cat.udl.eps.softarch.demo.repository.TestDetailProjection;
import cat.udl.eps.softarch.demo.repository.TestHistoryProjection;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.rest.core.config.RepositoryRestConfiguration;
import org.springframework.data.rest.webmvc.config.RepositoryRestConfigurer;
import org.springframework.web.servlet.config.annotation.CorsRegistry;

@Configuration
public class HomeFeedProjectionConfig implements RepositoryRestConfigurer {
    @Override
    public void configureRepositoryRestConfiguration(RepositoryRestConfiguration config, CorsRegistry cors) {
        // The report id is the reference number shown to the reporter (US-EST-33)
        config.exposeIdsFor(LeaderboardCorrection.class, Report.class);
        config.getProjectionConfiguration().addProjection(FeaturedTestProjection.class);
        config.getProjectionConfiguration().addProjection(LeaderboardSummaryProjection.class);
        config.getProjectionConfiguration().addProjection(AnswerKeyProjection.class);
        config.getProjectionConfiguration().addProjection(CatalogTestProjection.class);
        config.getProjectionConfiguration().addProjection(TestDetailProjection.class);
        config.getProjectionConfiguration().addProjection(TestHistoryProjection.class);
        config.getProjectionConfiguration().addProjection(MyBadgeProjection.class);
        config.getProjectionConfiguration().addProjection(MyReportProjection.class);
        config.getProjectionConfiguration().addProjection(ContentReportProjection.class);
        config.getProjectionConfiguration().addProjection(PlatformProblemProjection.class);
        config.getProjectionConfiguration().addProjection(ModerationTestProjection.class);
    }
}
