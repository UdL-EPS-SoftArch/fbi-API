package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Report;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

/** US-EST-43: track the status of my reports. */
public class TrackMyReportsStepDefs {

    private static final List<String> USERS = List.of("tracking-author", "tracking-reporter");

    private final StepDefs steps;
    private final ReportContentStepDefs contentReports;
    private final ReportPlatformProblemStepDefs platformProblems;
    private final UserRepository userRepository;
    private final JdbcTemplate jdbc;

    public TrackMyReportsStepDefs(StepDefs steps, ReportContentStepDefs contentReports,
                                  ReportPlatformProblemStepDefs platformProblems,
                                  UserRepository userRepository, JdbcTemplate jdbc) {
        this.steps = steps;
        this.contentReports = contentReports;
        this.platformProblems = platformProblems;
        this.userRepository = userRepository;
        this.jdbc = jdbc;
    }

    @Given("the administrator sets my report about {string} to {string}")
    public void adminSetsReport(String title, String status) throws Exception {
        adminSets(contentReports.lastReportAbout(title), status);
    }

    @Given("the administrator sets my platform problem to {string}")
    public void adminSetsPlatformProblem(String status) throws Exception {
        adminSets(platformProblems.lastPlatformProblem(), status);
    }

    @When("I open my reports")
    public void openMyReports() throws Exception {
        steps.result = steps.mockMvc.perform(get("/reports/search/findMine")
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @Then("my reports in order are")
    public void myReportsInOrder(DataTable table) throws Exception {
        List<Map<String, String>> expected = table.asMaps();
        List<JsonNode> rows = rows();
        assertEquals(expected.size(), rows.size(), "Unexpected number of reports");
        for (int i = 0; i < rows.size(); i++) {
            JsonNode row = rows.get(i);
            Map<String, String> want = expected.get(i);
            assertEquals(want.get("target"), row.path("target").asString());
            String test = want.get("test") == null ? "" : want.get("test");
            assertEquals(test, row.path("testTitle").isNull() ? "" : row.path("testTitle").asString());
            assertEquals(want.get("reason"), row.path("reason").asString());
            assertEquals(want.get("status"), row.path("status").asString());
            // The reporter and the test author are never part of the row
            assertFalse(row.has("reporter"));
        }
    }

    @Then("every report in my list has a creation date")
    public void everyReportHasADate() throws Exception {
        for (JsonNode row : rows()) {
            assertFalse(row.path("createdAt").asString().isBlank(), "A report has no creation date");
        }
    }

    @Then("my reports list is empty")
    public void myReportsListIsEmpty() throws Exception {
        openMyReports();
        assertTrue(rows().isEmpty(), "Another user's reports are listed");
    }

    @Then("I cannot open the report about {string}")
    public void cannotOpenReport(String title) throws Exception {
        int status = steps.mockMvc.perform(get("/reports/" + contentReports.lastReportAbout(title))
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andReturn().getResponse().getStatus();
        assertEquals(404, status);
    }

    @Then("I have no notifications")
    public void noNotifications() {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM notification WHERE recipient_id = ?",
                Integer.class, userId(AuthenticationStepDefs.currentUsername));
        assertEquals(0, count);
    }

    // The tracking users are kept between scenarios, so their notifications are removed
    @After("@US-EST-43")
    public void cleanup() {
        for (String user : USERS) {
            userRepository.findByUsername(user).ifPresent(found ->
                    jdbc.update("DELETE FROM notification WHERE recipient_id = ?", found.getId()));
        }
    }

    private void adminSets(Long reportId, String status) throws Exception {
        new AuthenticationStepDefs().iLoginAsWithPassword("admin", "password");
        steps.result = steps.mockMvc.perform(patch("/reports/" + reportId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"" + Report.Status.valueOf(status) + "\"}")
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
        assertEquals(200, steps.result.andReturn().getResponse().getStatus());
    }

    private Long userId(String username) {
        return userRepository.findByUsername(username).orElseThrow().getId();
    }

    private List<JsonNode> rows() throws Exception {
        assertEquals(200, steps.result.andReturn().getResponse().getStatus());
        JsonNode body = steps.mapper.readTree(steps.result.andReturn().getResponse().getContentAsString());
        List<JsonNode> rows = new ArrayList<>();
        body.path("_embedded").path("reports").forEach(rows::add);
        return rows;
    }
}
