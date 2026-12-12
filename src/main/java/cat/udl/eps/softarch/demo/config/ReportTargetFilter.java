package cat.udl.eps.softarch.demo.config;

import cat.udl.eps.softarch.demo.handler.ReportEventHandler;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

/**
 * Records whether a new report names a test or a question (US-EST-32). Data REST binds a URI the
 * user cannot see (a draft of another author) to null, which would silently turn a content report
 * into a platform report; the report handler uses this mark to reject it instead.
 */
final class ReportTargetFilter extends OncePerRequestFilter {

    private final ObjectMapper mapper = new ObjectMapper();

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return !HttpMethod.POST.matches(request.getMethod()) || !"/reports".equals(path);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        byte[] body = request.getInputStream().readAllBytes();
        try {
            JsonNode json = mapper.readTree(body);
            if (json != null && (named(json, "test") || named(json, "question"))) {
                request.setAttribute(ReportEventHandler.CONTENT_TARGET_REQUESTED, true);
            }
        } catch (JacksonException ignored) {
            // A malformed body is rejected by Data REST itself
        }
        chain.doFilter(new ReplayableRequestBody(request, body), response);
    }

    private static boolean named(JsonNode json, String field) {
        JsonNode value = json.get(field);
        return value != null && !value.isNull() && !value.asString("").isBlank();
    }
}
