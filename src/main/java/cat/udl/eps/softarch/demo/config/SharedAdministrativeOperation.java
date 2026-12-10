package cat.udl.eps.softarch.demo.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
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
    private static final PathPatternRequestMatcher TEST_ITEM =
            PathPatternRequestMatcher.withDefaults().matcher("/tests/{id}");
    private final ObjectMapper mapper = new ObjectMapper();
    private final LongPredicate officialTest;
    private final LongPredicate officialQuestion;

    SharedAdministrativeOperation(LongPredicate officialTest, LongPredicate officialQuestion) {
        this.officialTest = officialTest;
        this.officialQuestion = officialQuestion;
    }

    boolean matches(HttpServletRequest request, String path) {
        // Only inspect requests whose unauthenticated response has already been determined.
        if ("POST".equals(request.getMethod())) {
            return switch (path) {
                case "/tests" -> inspect(request, this::isAdministrativeTestWrite);
                case "/questions", "/test-previews", "/question-reorders" ->
                        inspect(request, body -> refersToOfficialResource(body, "test", officialTest));
                case "/answerOptions" ->
                        inspect(request, body -> refersToOfficialResource(body, "question", officialQuestion));
                default -> false;
            };
        }

        return ("PUT".equals(request.getMethod()) || "PATCH".equals(request.getMethod()))
                && TEST_ITEM.matches(request) && inspect(request, this::isAdministrativeTestWrite);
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
