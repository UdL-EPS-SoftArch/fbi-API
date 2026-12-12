package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Report;
import cat.udl.eps.softarch.demo.repository.ReportRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.json.JSONObject;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

/** US-ADM-28: resolve or dismiss submitted reports. */
public class ResolveReportsStepDefs {

    private static final List<String> USERS = List.of("resolution-author", "resolution-reporter");

    private final StepDefs steps;
    private final ReportContentStepDefs contentReports;
    private final ReportPlatformProblemStepDefs platformProblems;
    private final ReportRepository reportRepository;
    private final UserRepository userRepository;
    private final JdbcTemplate jdbc;
    private Long movedReportId;

    public ResolveReportsStepDefs(StepDefs steps, ReportContentStepDefs contentReports,
                                  ReportPlatformProblemStepDefs platformProblems, ReportRepository reportRepository,
                                  UserRepository userRepository, JdbcTemplate jdbc) {
        this.steps = steps;
        this.contentReports = contentReports;
        this.platformProblems = platformProblems;
        this.reportRepository = reportRepository;
        this.userRepository = userRepository;
        this.jdbc = jdbc;
    }

    @When("the administrator moves my report about {string} to {string}")
    public void moveReport(String title, String status) throws Exception {
        move(contentReports.lastReportAbout(title), status, null);
    }

    @When("the administrator moves my report about {string} to {string} with comment {string}")
    public void moveReportWithComment(String title, String status, String comment) throws Exception {
        move(contentReports.lastReportAbout(title), status, comment);
    }

    @When("the administrator moves my platform problem to {string}")
    public void movePlatformProblem(String status) throws Exception {
        move(platformProblems.lastPlatformProblem(), status, null);
    }

    @When("the administrator moves my platform problem to {string} with comment {string}")
    public void movePlatformProblemWithComment(String status, String comment) throws Exception {
        move(platformProblems.lastPlatformProblem(), status, comment);
    }

    /** Follows the permitted path to the status: through review to resolve, with a comment when closing. */
    @Given("the administrator has taken my report about {string} to {string}")
    public void takeReportTo(String title, String status) throws Exception {
        Long id = contentReports.lastReportAbout(title);
        movedReportId = id;
        switch (Report.Status.valueOf(status)) {
            case PENDING -> { }
            case IN_REVIEW -> moveOk(id, "IN_REVIEW", null);
            case RESOLVED -> {
                moveOk(id, "IN_REVIEW", null);
                moveOk(id, "RESOLVED", "Checked by the administrator");
            }
            case DISMISSED -> moveOk(id, "DISMISSED", "Checked by the administrator");
        }
    }

    @Then("the report is {string} and not closed")
    public void reportIsOpen(String status) {
        Report report = stored();
        assertEquals(Report.Status.valueOf(status), report.getStatus());
        assertNull(report.getResolvedBy());
        assertNull(report.getResolvedAt());
        assertNull(report.getResolutionComment());
    }

    @Then("the report is {string}, closed by {string} with comment {string}")
    public void reportIsClosed(String status, String admin, String comment) {
        Report report = stored();
        assertEquals(Report.Status.valueOf(status), report.getStatus());
        assertNotNull(report.getResolvedBy(), "Nobody closed the report");
        assertEquals(admin, report.getResolvedBy().getUsername());
        assertNotNull(report.getResolvedAt(), "The report has no closing date");
        assertEquals(comment, report.getResolutionComment());
    }

    @Then("the report is still {string}")
    public void reportIsStill(String status) {
        assertEquals(Report.Status.valueOf(status), stored().getStatus());
    }

    // The resolution users are kept between scenarios, so their notifications are removed
    @After("@US-ADM-28")
    public void cleanup() {
        for (String user : USERS) {
            userRepository.findByUsername(user).ifPresent(found ->
                    jdbc.update("DELETE FROM notification WHERE recipient_id = ?", found.getId()));
        }
    }

    private void moveOk(Long id, String status, String comment) throws Exception {
        move(id, status, comment);
        assertEquals(200, steps.result.andReturn().getResponse().getStatus(),
                steps.result.andReturn().getResponse().getContentAsString());
    }

    private void move(Long id, String status, String comment) throws Exception {
        movedReportId = id;
        new AuthenticationStepDefs().iLoginAsWithPassword("admin", "password");
        JSONObject body = new JSONObject().put("status", status);
        if (comment != null) {
            body.put("resolutionComment", comment);
        }
        steps.result = steps.mockMvc.perform(patch("/reports/" + id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body.toString())
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    // findAllById is not restricted by the ownership query, so it works for any logged-in user
    private Report stored() {
        assertNotNull(movedReportId, "No report was moved");
        var found = reportRepository.findAllById(List.of(movedReportId)).iterator();
        assertTrue(found.hasNext(), "Report " + movedReportId + " was not stored");
        return found.next();
    }
}
