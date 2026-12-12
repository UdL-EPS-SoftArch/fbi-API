package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** US-ADM-29: review general platform problems. */
public class ReviewPlatformProblemsStepDefs {

    private final StepDefs steps;
    private final UserRepository userRepository;
    private final JdbcTemplate jdbc;

    public ReviewPlatformProblemsStepDefs(StepDefs steps, UserRepository userRepository, JdbcTemplate jdbc) {
        this.steps = steps;
        this.userRepository = userRepository;
        this.jdbc = jdbc;
    }

    @Given("the platform problem of {string} on page {string} was reported {int} hours ago")
    public void reportedHoursAgo(String reporter, String page, int hours) {
        Long reporterId = userRepository.findByUsername(reporter).orElseThrow().getId();
        int updated = jdbc.update("UPDATE report SET created_at = ? WHERE reporter_id = ? AND page_url = ?",
                Timestamp.from(Instant.now().minus(Duration.ofHours(hours))), reporterId, page);
        assertEquals(1, updated, "Expected one platform problem of " + reporter + " on " + page);
    }

    @When("I open the platform problem queue")
    public void openQueue() throws Exception {
        perform(queue());
    }

    @When("I open the platform problem queue with category {string}")
    public void openQueueByCategory(String category) throws Exception {
        perform(queue().param("category", category));
    }

    @When("I open the platform problem queue with status {string}")
    public void openQueueByStatus(String status) throws Exception {
        perform(queue().param("status", status));
    }

    @When("I open the platform problem queue with category {string} and status {string}")
    public void openQueueByCategoryAndStatus(String category, String status) throws Exception {
        perform(queue().param("category", category).param("status", status));
    }

    /** Compares only the columns the table gives, in order, for the problems of the two reporters. */
    @Then("the platform problem queue from {string} and {string} is")
    public void queueIs(String reporter, String otherReporter, DataTable table) throws Exception {
        List<JsonNode> rows = rowsFrom(List.of(reporter, otherReporter));
        List<Map<String, String>> expected = table.asMaps();
        assertEquals(expected.size(), rows.size(), "Unexpected number of platform problems in the queue");
        for (int i = 0; i < rows.size(); i++) {
            JsonNode row = rows.get(i);
            for (Map.Entry<String, String> cell : expected.get(i).entrySet()) {
                String want = cell.getValue() == null ? "" : cell.getValue();
                assertEquals(want, value(row, cell.getKey()), "Column " + cell.getKey() + " of row " + (i + 1));
            }
        }
    }

    @Then("every problem in the platform problem queue has a creation date")
    public void everyProblemHasADate() throws Exception {
        for (JsonNode row : rowsFrom(null)) {
            assertFalse(text(row.path("createdAt")).isBlank(), "A platform problem has no creation date");
        }
    }

    private static String value(JsonNode row, String column) {
        return switch (column) {
            case "page" -> text(row.path("pageUrl"));
            case "category" -> text(row.path("category"));
            case "description" -> text(row.path("description"));
            case "screenshot" -> row.path("hasScreenshot").asBoolean() ? "yes" : "no";
            case "reporter" -> text(row.path("reporter"));
            case "status" -> text(row.path("status"));
            case "comment" -> text(row.path("resolutionComment"));
            case "same page" -> text(row.path("samePageRecentCount"));
            default -> throw new IllegalArgumentException("Unknown column " + column);
        };
    }

    private static MockHttpServletRequestBuilder queue() {
        return get("/reports/search/platformQueue").param("size", "1000");
    }

    private void perform(MockHttpServletRequestBuilder request) throws Exception {
        steps.result = steps.mockMvc.perform(request
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    // Other scenarios create reports without a test too, so only the given reporters are checked; null keeps all
    private List<JsonNode> rowsFrom(List<String> reporters) throws Exception {
        assertEquals(200, steps.result.andReturn().getResponse().getStatus());
        JsonNode body = steps.mapper.readTree(steps.result.andReturn().getResponse().getContentAsString());
        List<JsonNode> rows = new ArrayList<>();
        for (JsonNode row : body.path("_embedded").path("reports")) {
            if (reporters == null || reporters.contains(row.path("reporter").asString())) {
                rows.add(row);
            }
        }
        return rows;
    }

    private static String text(JsonNode node) {
        return node.isMissingNode() || node.isNull() ? "" : node.asString();
    }
}
