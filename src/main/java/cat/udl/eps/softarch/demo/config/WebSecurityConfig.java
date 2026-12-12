package cat.udl.eps.softarch.demo.config;

import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.LongPredicate;

import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.AnswerAttemptRepository;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.AuditLogService;
import cat.udl.eps.softarch.demo.service.LeaderboardPeriodService;
import cat.udl.eps.softarch.demo.service.RateLimitService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authorization.AuthenticatedAuthorizationManager;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.data.repository.query.SecurityEvaluationContextExtension;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.security.web.authentication.logout.HeaderWriterLogoutHandler;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.header.writers.ClearSiteDataHeaderWriter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.util.NumberUtils;

import cat.udl.eps.softarch.demo.service.SessionService;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class WebSecurityConfig {
    @Value("${allowed-origins}")
    String[] allowedOrigins;

    @Bean
    protected SecurityFilterChain securityFilterChain(
        HttpSecurity http,
        RateLimitService rateLimitService,
        LoginFailureEntryPoint loginFailureEntryPoint,
        PlatformTransactionManager transactionManager,
        TestAttemptRepository attempts,
        AnswerAttemptRepository answers,
        TestRepository tests,
        QuestionRepository questions,
        AnswerOptionRepository options,
        UserRepository users,
        AuditLogService audit,
        LeaderboardPeriodService periods,
        SessionService sessionService,
        SessionTokenLogoutHandler sessionTokenLogoutHandler) throws Exception {
        String[] publicReads = {
                "/", "/profile", "/profile/**",
                "/subjects", "/subjects/*", "/subjects/search/findByName", "/subjects/search/findByNameContainingIgnoreCase",
                "/tests", "/tests/*", "/tests/search/findByAuthor", "/tests/search/findBySubject", "/tests/search/findByTitleContaining",
                "/tests/search/findPublicPublishedBySubject", "/tests/search/featured", // RestProjectionPathFilter maps /featuredTests here
                "/tests/search/catalog", "/tests/search/catalogByPopularity", // Catalog search (US-COM-04)
                "/badges", "/badges/*", "/badges/search/findByName", "/badges/search/findByIsActive", "/badge-requirement-types",
                "/leaderboardPeriods", "/leaderboardPeriods/*", "/leaderboards", "/leaderboards/*", "/leaderboards/search/findByLeaderboardTypeOrderByRankAsc", "/leaderboards/search/findBySubjectOrderByRankAsc", "/leaderboards/search/findByUser",
                "/leaderboards/search/globalSummary", // RestProjectionPathFilter maps /leaderboardSummary here
                "/users/*", "/users/search/findByUsernameContaining", "/users/search/publicProfile"
        };
        var paths = PathPatternRequestMatcher.withDefaults();
        BiPredicate<Authentication, Long> foreignAttempt = (viewer, id) -> attempts.findSnapshotById(id)
                .filter(attempt -> !viewer.getName().equals(attempt.getOwnerUsername()))
                .isPresent();
        BiPredicate<Authentication, Long> foreignAnswer = (viewer, id) -> answers.findSnapshotById(id)
                .filter(answer -> !viewer.getName().equals(answer.getOwnerUsername()))
                .isPresent();
        BiPredicate<Authentication, Long> foreignUser = (viewer, id) ->
                !(viewer.getPrincipal() instanceof User user && id.equals(user.getId())) && users.existsById(id);
        LongPredicate officialTest = id -> tests.findSnapshotById(id)
                .filter(test -> test.getTestType() == Test.TestType.OFFICIAL)
                .isPresent();
        LongPredicate officialQuestion = id -> questions.findSnapshotById(id)
                .filter(question -> question.getTestType() == Test.TestType.OFFICIAL)
                .isPresent();
        LongPredicate officialOption = id -> options.findSnapshotById(id)
                .filter(option -> option.getTestType() == Test.TestType.OFFICIAL)
                .isPresent();
        RequestMatcher auditRoutes = new OrRequestMatcher(paths.matcher("/auditEntries"), paths.matcher("/auditEntries/**"));
        RequestMatcher administrativeRoutes = new OrRequestMatcher(
                requests(paths, HttpMethod.POST, "/test-validations", "/subjects", "/badges", "/leaderboards",
                        "/notifications", "/administrator-role-changes", "/account-suspension-changes",
                        "/leaderboard-period-closures", "/leaderboard-corrections",
                        "/leaderboard-correction-applications", "/leaderboard-correction-cancellations",
                        "/featured-test-selections"),
                requests(paths, HttpMethod.PUT, "/subjects/*", "/badges/*", "/leaderboards/*", "/reports/*"),
                requests(paths, HttpMethod.PATCH, "/subjects/*", "/badges/*", "/leaderboards/*", "/reports/*"),
                requests(paths, HttpMethod.DELETE, "/subjects/*", "/badges/*", "/leaderboards/*", "/reports/*",
                        "/userBadges/*"),
                officialResource(officialTest, writeRequests(paths, "/tests/{id}")),
                officialResource(officialQuestion, writeRequests(paths, "/questions/{id}")),
                officialResource(officialOption, writeRequests(paths, "/answerOptions/{id}")),
                officialResource(officialTest, readRequests(paths, "/tests/{id}/publicationCheck")),
                new OrRequestMatcher(readRequests(paths, "/tests/search/adminBySubject")),
                new OrRequestMatcher(readRequests(paths, "/reports/search/contentQueue")), // US-ADM-20
                new OrRequestMatcher(readRequests(paths, "/reports/search/platformQueue")), // US-ADM-29
                new OrRequestMatcher(readRequests(paths, "/testAttempts/search/generalStatistics")),
                new OrRequestMatcher(readRequests(paths, "/testAttempts/search/subjectStatistics")),
                new OrRequestMatcher(readRequests(paths, "/testAttempts/search/testStatistics")),
                new OrRequestMatcher(readRequests(paths, "/testAttempts/search/studentParticipation")),
                auditRoutes);
        var sharedOperations = new SharedAdministrativeOperation(officialTest, officialQuestion);
        var auditDenials = new AdministrativeDenialAuditFilter(administrativeRoutes, sharedOperations, audit);

        http.addFilterBefore(new OfficialContentAuthorizationFilter(sharedOperations), AuthorizationFilter.class)
            .addFilterAfter(new QuestionTransactionFilter(transactionManager, attempts, tests, periods), AuthorizationFilter.class)
            .addFilterAfter(new UserProfileWriteFilter(), AuthorizationFilter.class)
            .addFilterAfter(new ReportTargetFilter(), AuthorizationFilter.class)
            .addFilterAfter(new AuditLogReadOnlyFilter(auditRoutes), AuthorizationFilter.class)
            .authorizeHttpRequests((auth) -> auth
                .requestMatchers(HttpMethod.POST, "/password-changes").authenticated()
                .requestMatchers("/password-changes/**").denyAll()
                .requestMatchers(HttpMethod.POST, "/account-deletions").authenticated()
                .requestMatchers("/account-deletions/**").denyAll()
                .requestMatchers(administrativeRoutes).hasRole("ADMIN")
                .requestMatchers("/test-validations", "/test-validations/**").denyAll()
                .requestMatchers("/administrator-role-changes", "/administrator-role-changes/**").denyAll()
                .requestMatchers("/featured-test-selections", "/featured-test-selections/**").denyAll()
                .requestMatchers("/account-suspension-changes", "/account-suspension-changes/**").denyAll()
                .requestMatchers("/leaderboard-period-closures", "/leaderboard-period-closures/**").denyAll()
                .requestMatchers("/leaderboard-corrections", "/leaderboard-corrections/**",
                        "/leaderboard-correction-applications", "/leaderboard-correction-applications/**",
                        "/leaderboard-correction-cancellations", "/leaderboard-correction-cancellations/**").denyAll()
                .requestMatchers(HttpMethod.POST, "/password-reset-requests", "/password-reset-validations", "/password-reset-confirmations").permitAll()
                .requestMatchers("/password-reset-requests/**", "/password-reset-validations/**", "/password-reset-confirmations/**").denyAll()
                .requestMatchers(HttpMethod.POST, "/email-verification-requests", "/email-verifications").permitAll()
                .requestMatchers("/email-verification-requests/**", "/email-verifications/**").denyAll()
                .requestMatchers(HttpMethod.GET, "/identity").authenticated()
                .requestMatchers(HttpMethod.GET, "/users").authenticated()
                .requestMatchers(HttpMethod.POST, "/users").anonymous()
                .requestMatchers(HttpMethod.POST, "/users/*").denyAll()
                // US-EST-36: the score breakdown is private, even for administrators
                .requestMatchers(readRequests(paths, "/users/{id}/scoreBreakdown"))
                    .access(resourceAccess(WebSecurityConfig::itemId, foreignUser, false))
                .requestMatchers(HttpMethod.GET, "/featuredTests", "/leaderboardSummary").permitAll()
                .requestMatchers(HttpMethod.GET, "/subjects/*", "/tests/*", "/badges/*", "/leaderboards/*").permitAll() // Public area for visitors
                .requestMatchers(HttpMethod.GET, publicReads).permitAll()
                .requestMatchers(HttpMethod.HEAD, publicReads).permitAll()
                .requestMatchers(readRequests(paths, "/testAttempts/search/myHistory"))
                    .access(resourceAccess(referenceId("user"), foreignUser, false))
                .requestMatchers(readRequests(paths, "/testAttempts/search/findByUser"))
                    .access(resourceAccess(referenceId("user"), foreignUser, true))
                // Check the reference before Data REST resolves it through the ownership-filtered repository.
                .requestMatchers(readRequests(paths, "/answerAttempts/search/findByAttempt"))
                    .access(resourceAccess(referenceId("attempt"), foreignAttempt, true))
                .requestMatchers(readRequests(paths, "/testAttempts/{id}/**"))
                    .access(resourceAccess(WebSecurityConfig::itemId, foreignAttempt, true))
                .requestMatchers(readRequests(paths, "/answerAttempts/{id}/**"))
                    .access(resourceAccess(WebSecurityConfig::itemId, foreignAnswer, true))
                .requestMatchers(HttpMethod.POST, "/*/*/*/**").denyAll()
                .requestMatchers(HttpMethod.PUT, "/*/*/*/**").denyAll()
                .requestMatchers(HttpMethod.PATCH, "/*/*/*/**").denyAll()
                .requestMatchers(HttpMethod.DELETE, "/*/*/*/**").denyAll()
                .requestMatchers(HttpMethod.GET, "/*/*").authenticated()
                .requestMatchers(HttpMethod.POST, "/*/*").authenticated()
                .requestMatchers(HttpMethod.PUT, "/*/*").authenticated()
                .requestMatchers(HttpMethod.PATCH, "/*/*").authenticated()
                .requestMatchers(HttpMethod.DELETE, "/*/*").authenticated()
                .anyRequest().authenticated())
            .csrf((csrf) -> csrf.disable())
            .sessionManagement((session) -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .cors((cors) -> cors.configurationSource(corsConfigurationSource()))
            .exceptionHandling(exceptions -> exceptions.accessDeniedHandler(auditDenials))

            // After CORS, so a 429 still carries CORS headers; before Basic auth, so blocked requests skip the password check.
            .addFilterBefore(new RateLimitFilter(rateLimitService), BasicAuthenticationFilter.class)
            .httpBasic((httpBasic) -> httpBasic
                    .realmName(LoginFailureEntryPoint.REALM)
                    .authenticationEntryPoint(loginFailureEntryPoint))
            // Session tokens (US-AUT-06): "Authorization: Bearer <token>", issued by POST /sessions
            .addFilterBefore(new SessionTokenAuthenticationFilter(sessionService, loginFailureEntryPoint),
                    BasicAuthenticationFilter.class)
            .addFilterBefore(auditDenials, SessionTokenAuthenticationFilter.class)
            // POST /logout deletes the session token and asks the browser to clear its cache
            .logout((logout) -> logout
                    .logoutRequestMatcher(PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/logout"))
                    .addLogoutHandler(sessionTokenLogoutHandler)
                    .addLogoutHandler(new HeaderWriterLogoutHandler(
                            new ClearSiteDataHeaderWriter(ClearSiteDataHeaderWriter.Directive.CACHE)))
                    .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)));
        return http.build();
    }

    private static RequestMatcher[] readRequests(PathPatternRequestMatcher.Builder paths, String pattern) {
        return new RequestMatcher[]{paths.matcher(HttpMethod.GET, pattern), paths.matcher(HttpMethod.HEAD, pattern)};
    }

    private static RequestMatcher[] writeRequests(PathPatternRequestMatcher.Builder paths, String pattern) {
        return new RequestMatcher[]{paths.matcher(HttpMethod.PUT, pattern), paths.matcher(HttpMethod.PATCH, pattern),
                paths.matcher(HttpMethod.DELETE, pattern)};
    }

    private static RequestMatcher requests(PathPatternRequestMatcher.Builder paths, HttpMethod method, String... patterns) {
        return new OrRequestMatcher(Arrays.stream(patterns).map(pattern -> paths.matcher(method, pattern)).toList());
    }

    private static RequestMatcher officialResource(LongPredicate isOfficial, RequestMatcher... matchers) {
        RequestMatcher routes = new OrRequestMatcher(matchers);
        return request -> {
            var match = routes.matcher(request);
            return match.isMatch() && parseId(match.getVariables().get("id")).filter(isOfficial::test).isPresent();
        };
    }

    private static AuthorizationManager<RequestAuthorizationContext> resourceAccess(
            Function<RequestAuthorizationContext, Optional<Long>> requestedId,
            BiPredicate<Authentication, Long> isForbidden,
            boolean allowAdministrators) {
        return AuthorizationManagers.allOf(AuthenticatedAuthorizationManager.authenticated(), (authentication, context) -> {
            var viewer = authentication.get();
            if (allowAdministrators && viewer.getAuthorities().stream()
                    .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()))) {
                return new AuthorizationDecision(true);
            }
            boolean forbidden = requestedId.apply(context).filter(id -> isForbidden.test(viewer, id)).isPresent();
            return new AuthorizationDecision(!forbidden);
        });
    }

    private static Optional<Long> itemId(RequestAuthorizationContext context) {
        return parseId(context.getVariables().get("id"));
    }

    private static Function<RequestAuthorizationContext, Optional<Long>> referenceId(String parameter) {
        return context -> resourceReferenceId(context.getRequest().getParameter(parameter));
    }

    static Optional<Long> resourceReferenceId(String reference) {
        if (reference == null) {
            return Optional.empty();
        }
        try {
            String path = URI.create(reference).getPath();
            if (path == null) {
                return Optional.empty();
            }
            // Data REST also resolves an entity reference from the last path segment of its URI.
            String[] segments = path.split("/");
            return segments.length < 2 ? Optional.empty() : parseId(segments[segments.length - 1]);
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    private static Optional<Long> parseId(String value) {
        try {
            return Optional.of(NumberUtils.parseNumber(value, Long.class));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration corsConfiguration = new CorsConfiguration();
        corsConfiguration.setAllowedOriginPatterns(Arrays.asList(allowedOrigins));
        corsConfiguration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        corsConfiguration.setAllowedHeaders(List.of("*"));
        corsConfiguration.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", corsConfiguration);
        return source;
    }

    @Bean
    public SecurityEvaluationContextExtension securityEvaluationContextExtension() {
        return new SecurityEvaluationContextExtension();
    }
}
