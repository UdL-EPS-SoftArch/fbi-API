package cat.udl.eps.softarch.demo.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/** Rejects writes before Spring Data REST tries to deserialize the read-only entity. */
final class AuditLogReadOnlyFilter extends OncePerRequestFilter {
    private static final Set<String> ALLOWED_METHODS = Set.of("GET", "HEAD", "OPTIONS");
    private final RequestMatcher auditRoutes;

    AuditLogReadOnlyFilter(RequestMatcher auditRoutes) {
        this.auditRoutes = auditRoutes;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return ALLOWED_METHODS.contains(request.getMethod()) || !auditRoutes.matches(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader(HttpHeaders.ALLOW, "GET, HEAD, OPTIONS");
        response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
    }
}
