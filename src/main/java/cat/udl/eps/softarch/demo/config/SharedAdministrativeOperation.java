package cat.udl.eps.softarch.demo.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.LongPredicate;
import java.util.function.Predicate;

/** Identifies administrative requests rejected before a shared route reaches its event handler. */
final class SharedAdministrativeOperation {
    private static final PathPatternRequestMatcher.Builder PATHS = PathPatternRequestMatcher.withDefaults();
    private static final RequestMatcher TEST_CREATION = PATHS.matcher(HttpMethod.POST, "/tests");
    private static final RequestMatcher TEST_UPDATE = new OrRequestMatcher(
            PATHS.matcher(HttpMethod.PUT, "/tests/{id}"), PATHS.matcher(HttpMethod.PATCH, "/tests/{id}"));
    private static final RequestMatcher TEST_CONTENT = new OrRequestMatcher(
            PATHS.matcher(HttpMethod.POST, "/questions"),
            PATHS.matcher(HttpMethod.POST, "/test-previews"),
            PATHS.matcher(HttpMethod.POST, "/question-reorders"));
    private static final RequestMatcher ANSWER_OPTIONS = PATHS.matcher(HttpMethod.POST, "/answerOptions");
    private final ObjectMapper mapper = new ObjectMapper();
    private final LongPredicate officialTest;
    private final LongPredicate officialQuestion;

    SharedAdministrativeOperation(LongPredicate officialTest, LongPredicate officialQuestion) {
        this.officialTest = officialTest;
        this.officialQuestion = officialQuestion;
    }

    boolean matches(HttpServletRequest request) {
        if (TEST_CREATION.matches(request) || TEST_UPDATE.matches(request)) {
            return inspect(request, this::isAdministrativeTestWrite);
        }
        return referencesOfficialContent(request);
    }

    boolean acceptsContentReference(HttpServletRequest request) {
        return TEST_CONTENT.matches(request) || ANSWER_OPTIONS.matches(request);
    }

    boolean referencesOfficialContent(HttpServletRequest request) {
        if (TEST_CONTENT.matches(request)) {
            return inspect(request, body -> refersToOfficialResource(body, "test", officialTest));
        }
        return ANSWER_OPTIONS.matches(request)
                && inspect(request, body -> refersToOfficialResource(body, "question", officialQuestion));
    }

    private boolean inspect(HttpServletRequest request, Predicate<JsonParser> classify) {
        try (JsonParser body = mapper.createParser(request.getInputStream())) {
            body.nextToken();
            return classify.test(body);
        } catch (IOException | JacksonException ignored) {
            // A malformed or unavailable body cannot identify the administrative operation.
            return false;
        }
    }

    private boolean isAdministrativeTestWrite(JsonParser body) {
        if (body.currentToken() == JsonToken.START_ARRAY) {
            while (body.nextToken() == JsonToken.START_OBJECT) {
                Map<String, String> patch = readFields(body, Set.of("op", "path", "value"));
                String operation = patch.get("op");
                String property = patch.get("path");
                String value = patch.get("value");
                if (("add".equals(operation) || "replace".equals(operation))
                        && (("/testType".equals(property) && "OFFICIAL".equals(value))
                            || ("/status".equals(property) && "WITHDRAWN".equals(value)))) {
                    return true;
                }
            }
            return false;
        }
        Map<String, String> fields = readFields(body, Set.of("testType", "status"));
        return "OFFICIAL".equals(fields.get("testType")) || "WITHDRAWN".equals(fields.get("status"));
    }

    private boolean refersToOfficialResource(JsonParser body, String property, LongPredicate isOfficial) {
        return WebSecurityConfig.resourceReferenceId(readFields(body, Set.of(property)).get(property))
                .filter(isOfficial::test).isPresent();
    }

    /** Read only the fields needed for classification, without retaining unrelated content or answers. */
    private Map<String, String> readFields(JsonParser body, Set<String> names) {
        var fields = new HashMap<String, String>();
        if (body.currentToken() == JsonToken.START_OBJECT) {
            while (body.nextToken() == JsonToken.PROPERTY_NAME) {
                String name = body.currentName();
                JsonToken value = body.nextToken();
                if (names.contains(name)) {
                    fields.put(name, value == JsonToken.VALUE_STRING ? body.getString() : null);
                }
                body.skipChildren();
            }
        }
        return fields;
    }
}
