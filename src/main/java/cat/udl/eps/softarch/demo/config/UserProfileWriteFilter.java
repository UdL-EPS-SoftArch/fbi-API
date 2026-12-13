package cat.udl.eps.softarch.demo.config;

import cat.udl.eps.softarch.demo.domain.User;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Rejects protected fields before Spring Data REST can discard them during binding. */
final class UserProfileWriteFilter extends OncePerRequestFilter {
    private static final RequestMatcher PATCH = PathPatternRequestMatcher.withDefaults()
            .matcher(HttpMethod.PATCH, "/users/{id}");
    private static final RequestMatcher PUT = PathPatternRequestMatcher.withDefaults()
            .matcher(HttpMethod.PUT, "/users/{id}");
    private static final Set<String> PROTECTED_FIELDS = Set.of("role", "suspended", "scores", "history", "badges");
    // A JSON string can encode each avatar character as a six-byte Unicode escape.
    private static final int MAX_REQUEST_BYTES = 6 * User.MAX_AVATAR_DATA_URI_LENGTH + 64 * 1024;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    static boolean isProfileWrite(HttpServletRequest request) {
        return PATCH.matches(request) || PUT.matches(request);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !isProfileWrite(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        byte[] body = request.getInputStream().readNBytes(MAX_REQUEST_BYTES + 1);
        if (body.length > MAX_REQUEST_BYTES) {
            writeError(response, HttpStatus.BAD_REQUEST, "Profile update is too large");
            return;
        }
        if (hasProtectedFields(body)) {
            writeError(response, HttpStatus.BAD_REQUEST, "Role, suspension status, scores, history and badges cannot be edited");
            return;
        }
        chain.doFilter(new ProfileRequest(request, body), response);
    }

    private static boolean hasProtectedFields(byte[] body) {
        try {
            JsonNode json = MAPPER.readTree(body);
            if (hasProtectedProperties(json)) {
                return true;
            }
            if (json != null && json.isArray()) {
                for (JsonNode operation : json) {
                    String path = operation.path("path").asString();
                    if (isProtectedPath(path) || (path.isEmpty() && hasProtectedProperties(operation.path("value")))
                            || ("move".equals(operation.path("op").asString())
                                && isProtectedPath(operation.path("from").asString()))) {
                        return true;
                    }
                }
            }
            return false;
        } catch (JacksonException ex) {
            // Spring Data REST handles malformed input and unsupported request formats.
            return false;
        }
    }

    private static boolean hasProtectedProperties(JsonNode json) {
        return json != null && json.isObject() && PROTECTED_FIELDS.stream().anyMatch(json::has);
    }

    private static boolean isProtectedPath(String pointer) {
        return PROTECTED_FIELDS.stream().anyMatch(field ->
                pointer.equals("/" + field) || pointer.startsWith("/" + field + "/"));
    }

    static void writeError(HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        MAPPER.writeValue(response.getOutputStream(), Map.of("message", message));
    }

    private static final class ProfileRequest extends HttpServletRequestWrapper {
        private final byte[] body;

        private ProfileRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            var input = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override public int read() { return input.read(); }
                @Override public int read(byte[] bytes, int offset, int length) {
                    return input.read(bytes, offset, length);
                }
                @Override public boolean isFinished() { return input.available() == 0; }
                @Override public boolean isReady() { return true; }
                @Override public void setReadListener(ReadListener listener) {
                    throw new UnsupportedOperationException("Profile updates are read synchronously");
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }
    }
}
