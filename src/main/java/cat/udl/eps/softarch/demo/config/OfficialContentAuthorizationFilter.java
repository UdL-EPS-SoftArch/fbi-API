package cat.udl.eps.softarch.demo.config;

import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.service.AdministrativeAccessDeniedException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Checks the referenced test type before Data REST applies visibility during URI binding. */
final class OfficialContentAuthorizationFilter extends OncePerRequestFilter {
    private final SharedAdministrativeOperation sharedOperations;

    OfficialContentAuthorizationFilter(SharedAdministrativeOperation sharedOperations) {
        this.sharedOperations = sharedOperations;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof User user && user.getRole() != User.Role.ADMIN
                && sharedOperations.acceptsContentReference(request)) {
            var replayable = new ReplayableRequestBody(request, request.getInputStream().readAllBytes());
            if (sharedOperations.referencesOfficialContent(replayable)) {
                throw new AdministrativeAccessDeniedException("Only administrators can manage official test content");
            }
            request = replayable;
        }
        chain.doFilter(request, response);
    }
}
