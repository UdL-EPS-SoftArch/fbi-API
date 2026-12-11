package cat.udl.eps.softarch.demo.config;

import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.service.AdministrativeAccessDeniedException;
import cat.udl.eps.softarch.demo.service.AuditLogService;
import jakarta.persistence.PersistenceException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.transaction.TransactionException;
import org.springframework.web.filter.OncePerRequestFilter;

final class AdministrativeDenialAuditFilter extends OncePerRequestFilter implements AccessDeniedHandler {
    private static final String ROLE_DENIAL = AdministrativeDenialAuditFilter.class.getName() + ".roleDenial";
    private static final Logger LOG = LoggerFactory.getLogger(AdministrativeDenialAuditFilter.class);

    private final RequestMatcher administrativeRoutes;
    private final SharedAdministrativeOperation sharedOperation;
    private final AuditLogService audit;
    private final AccessDeniedHandler defaultHandler = new AccessDeniedHandlerImpl();

    AdministrativeDenialAuditFilter(RequestMatcher administrativeRoutes, SharedAdministrativeOperation sharedOperation,
                                     AuditLogService audit) {
        this.administrativeRoutes = administrativeRoutes;
        this.sharedOperation = sharedOperation;
        this.audit = audit;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException exception)
            throws IOException, ServletException {
        if (exception instanceof AdministrativeAccessDeniedException) {
            request.setAttribute(ROLE_DENIAL, Boolean.TRUE);
        }
        defaultHandler.handle(request, response, exception);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        chain.doFilter(request, response);
        int status = response.getStatus();
        if (status != HttpServletResponse.SC_UNAUTHORIZED && status != HttpServletResponse.SC_FORBIDDEN) {
            return;
        }
        try {
            String path = request.getRequestURI().substring(request.getContextPath().length());
            if (request.getAttribute(ROLE_DENIAL) == null && !administrativeRoutes.matches(request)
                    && !(status == HttpServletResponse.SC_UNAUTHORIZED && sharedOperation.matches(request, path))) {
                return;
            }
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            String actor = authentication != null && authentication.getPrincipal() instanceof User user
                    ? user.getUsername() : "anonymous";
            audit.recordDenied(actor, request.getMethod() + " " + path, "Administrative access denied (HTTP " + status + ")");
        } catch (DataAccessException | PersistenceException | TransactionException exception) {
            LOG.error("Could not persist an administrative access denial", exception);
        }
    }
}
