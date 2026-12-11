package cat.udl.eps.softarch.demo.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequestWrapper;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.service.LeaderboardPeriodService;
import tools.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/** Keeps repository writes and their derived updates or audit entries in one transaction. */
public class QuestionTransactionFilter extends OncePerRequestFilter {
    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");
    private static final PathPatternRequestMatcher.Builder PATHS = PathPatternRequestMatcher.withDefaults();
    private static final RequestMatcher TEST_ITEM = PATHS.matcher("/tests/{id}");
    private static final RequestMatcher AUDITED_RESOURCES = new OrRequestMatcher(
            PATHS.matcher("/badges"), PATHS.matcher("/badges/{id}"), PATHS.matcher("/reports/{id}"),
            PATHS.matcher("/subjects/{id}"));
    private static final RequestMatcher REVOKE_BADGE = PATHS.matcher(HttpMethod.DELETE, "/userBadges/{id}");
    private static final RequestMatcher LEADERBOARD_RESOURCES = new OrRequestMatcher(
            PATHS.matcher("/leaderboards"), PATHS.matcher("/leaderboards/{id}"));
    private static final RequestMatcher CORRECTION_COMMANDS = new OrRequestMatcher(
            PATHS.matcher(HttpMethod.POST, "/leaderboard-corrections"),
            PATHS.matcher(HttpMethod.POST, "/leaderboard-correction-applications"),
            PATHS.matcher(HttpMethod.POST, "/leaderboard-correction-cancellations"));
    public static final String SUBMISSION_RETRY = QuestionTransactionFilter.class.getName() + ".submissionRetry";
    /** Set when the body of a test update says which visibility the author wants (US-EST-38). */
    public static final String VISIBILITY_CHOSEN = QuestionTransactionFilter.class.getName() + ".visibilityChosen";
    private final PlatformTransactionManager transactionManager;
    private final TestAttemptRepository attempts;
    private final TestRepository tests;
    private final LeaderboardPeriodService periods;
    private final ObjectMapper mapper = new ObjectMapper();

    public QuestionTransactionFilter(PlatformTransactionManager transactionManager, TestAttemptRepository attempts,
                                     TestRepository tests, LeaderboardPeriodService periods) {
        this.transactionManager = transactionManager;
        this.attempts = attempts;
        this.tests = tests;
        this.periods = periods;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        boolean questionWrite = WRITE_METHODS.contains(request.getMethod())
                && (path.equals("/questions") || path.matches("/questions/[^/]+")
                    || path.equals("/answerOptions") || path.matches("/answerOptions/[^/]+"));
        boolean reorder = request.getMethod().equals("POST") && path.equals("/question-reorders");
        boolean validation = request.getMethod().equals("POST") && path.equals("/test-validations");
        boolean attemptCreate = request.getMethod().equals("POST") && path.equals("/testAttempts");
        boolean attemptUpdate = Set.of("PUT", "PATCH").contains(request.getMethod())
                && path.matches("/testAttempts/[^/]+");
        boolean answerWrite = WRITE_METHODS.contains(request.getMethod())
                && (path.equals("/answerAttempts") || path.matches("/answerAttempts/[^/]+"));
        boolean auditedWrite = (WRITE_METHODS.contains(request.getMethod()) && AUDITED_RESOURCES.matches(request))
                || REVOKE_BADGE.matches(request);
        return testWriteId(request) == null
                && !questionWrite && !attemptUpdate && !reorder && !validation && !attemptCreate && !answerWrite
                && !auditedWrite && !isLeaderboardWrite(request) && !CORRECTION_COMMANDS.matches(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        TransactionStatus transaction = transactionManager.getTransaction(new DefaultTransactionDefinition());
        try {
            if (isLeaderboardWrite(request)) {
                periods.lockActivePeriod();
            }
            String path = request.getRequestURI().substring(request.getContextPath().length());
            Long testId = testWriteId(request);
            if (testId != null) {
                // Serialize publication and deletion with content and attempt changes before loading the test.
                tests.lockForContentChange(testId);
                if (!request.getMethod().equals("DELETE")) {
                    byte[] body = request.getInputStream().readAllBytes();
                    request.setAttribute(VISIBILITY_CHOSEN, choosesVisibility(body));
                    request = withBody(request, body);
                }
            }
            if (Set.of("PUT", "PATCH").contains(request.getMethod()) && path.matches("/testAttempts/[0-9]+")) {
                long id = Long.parseLong(path.substring(path.lastIndexOf('/') + 1));
                attempts.findSnapshotById(id).ifPresent(snapshot -> tests.lockForContentChange(snapshot.getTestId()));
                if (request.getMethod().equals("PATCH")) {
                    byte[] body = request.getInputStream().readAllBytes();
                    try {
                        var json = mapper.readTree(body);
                        if (json != null && json.isObject() && json.size() == 1
                                && json.has("status") && "SUBMITTED".equals(json.get("status").asString())) {
                            request.setAttribute(SUBMISSION_RETRY, Boolean.TRUE);
                        }
                    } catch (RuntimeException ignored) {
                        // Let Spring Data REST report malformed request bodies.
                    }
                    request = withBody(request, body);
                }
            }
            chain.doFilter(request, response);
            if (response.getStatus() >= 400) {
                transactionManager.rollback(transaction);
            } else {
                transactionManager.commit(transaction);
            }
        } catch (IOException | ServletException | RuntimeException | Error failure) {
            if (!transaction.isCompleted()) {
                transactionManager.rollback(transaction);
            }
            throw failure;
        }
    }

    private boolean isLeaderboardWrite(HttpServletRequest request) {
        return WRITE_METHODS.contains(request.getMethod()) && LEADERBOARD_RESOURCES.matches(request);
    }

    // Accepts both a JSON object (PUT, merge patch) and a list of JSON Patch operations
    private boolean choosesVisibility(byte[] body) {
        try {
            var json = mapper.readTree(body);
            if (json.isArray()) {
                return json.valueStream().anyMatch(operation -> "/isPublic".equals(operation.path("path").asString("")));
            }
            return json.hasNonNull("isPublic");
        } catch (RuntimeException ignored) {
            return false; // Spring Data REST reports malformed request bodies.
        }
    }

    // The body has been read here, so it has to be offered again to the rest of the chain
    private HttpServletRequest withBody(HttpServletRequest request, byte[] body) {
        return new HttpServletRequestWrapper(request) {
            @Override
            public ServletInputStream getInputStream() {
                ByteArrayInputStream input = new ByteArrayInputStream(body);
                return new ServletInputStream() {
                    @Override public int read() { return input.read(); }
                    @Override public boolean isFinished() { return input.available() == 0; }
                    @Override public boolean isReady() { return true; }
                    @Override public void setReadListener(ReadListener listener) { }
                };
            }
            @Override
            public BufferedReader getReader() {
                return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
            }
        };
    }

    private Long testWriteId(HttpServletRequest request) {
        if (!Set.of("PUT", "PATCH", "DELETE").contains(request.getMethod())) {
            return null;
        }
        String id = TEST_ITEM.matcher(request).getVariables().get("id");
        if (id == null) {
            return null;
        }
        try {
            return Long.parseLong(id);
        } catch (NumberFormatException ignored) {
            return null; // Spring Data REST handles IDs outside the supported range.
        }
    }
}
