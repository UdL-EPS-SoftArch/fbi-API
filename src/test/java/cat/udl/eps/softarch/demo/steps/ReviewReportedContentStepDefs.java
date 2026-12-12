package cat.udl.eps.softarch.demo.steps;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** US-ADM-20: review reported content. */
public class ReviewReportedContentStepDefs {

    private final StepDefs steps;
    private final ReportContentStepDefs contentReports;

    public ReviewReportedContentStepDefs(StepDefs steps, ReportContentStepDefs contentReports) {
        this.steps = steps;
        this.contentReports = contentReports;
    }

    @When("I open the content report queue")
    public void openQueue() throws Exception {
        perform(queue());
    }

    @When("I open the content report queue with reason {string}")
    public void openQueueByReason(String reason) throws Exception {
        perform(queue().param("reason", reason));
    }

    @When("I open the content report queue with status {string}")
    public void openQueueByStatus(String status) throws Exception {
        perform(queue().param("status", status));
    }

    @When("I open the content report queue with reason {string} and status {string}")
    public void openQueueByReasonAndStatus(String reason, String status) throws Exception {
        perform(queue().param("reason", reason).param("status", status));
    }

    @Then("the queue for the tests of {string} is")
    public void queueIs(String author, DataTable table) throws Exception {
        List<JsonNode> rows = rowsAbout(contentReports.testTitlesBy(author));
        List<Map<String, String>> expected = table.asMaps();
        assertEquals(expected.size(), rows.size(), "Unexpected number of reports in the queue");
        for (int i = 0; i < rows.size(); i++) {
            JsonNode row = rows.get(i);
            Map<String, String> want = expected.get(i);
            assertEquals(want.get("test"), row.path("testTitle").asString());
            assertEquals(blank(want.get("question")), text(row.path("questionText")));
            assertEquals(want.get("reason"), row.path("reason").asString());
            assertEquals(want.get("reporter"), row.path("reporter").asString());
            assertEquals(want.get("status"), row.path("status").asString());
        }
    }

    @Then("every report in the queue has a creation date")
    public void everyReportHasADate() throws Exception {
        for (JsonNode row : rowsAbout(null)) {
            assertFalse(text(row.path("createdAt")).isBlank(), "A report in the queue has no creation date");
        }
    }

    private static MockHttpServletRequestBuilder queue() {
        return get("/reports/search/contentQueue").param("size", "1000");
    }

    private void perform(MockHttpServletRequestBuilder request) throws Exception {
        steps.result = steps.mockMvc.perform(request
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    // Other scenarios may leave reports behind, so only the given tests are checked; null keeps every row
    private List<JsonNode> rowsAbout(Set<String> titles) throws Exception {
        assertEquals(200, steps.result.andReturn().getResponse().getStatus());
        JsonNode body = steps.mapper.readTree(steps.result.andReturn().getResponse().getContentAsString());
        List<JsonNode> rows = new ArrayList<>();
        for (JsonNode row : body.path("_embedded").path("reports")) {
            if (titles == null || titles.contains(row.path("testTitle").asString())) {
                rows.add(row);
            }
        }
        return rows;
    }

    private static String text(JsonNode node) {
        return node.isMissingNode() || node.isNull() ? "" : node.asString();
    }

    private static String blank(String value) {
        return value == null ? "" : value;
    }
}
