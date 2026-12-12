package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Report;
import cat.udl.eps.softarch.demo.repository.ReportRepository;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.json.JSONObject;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** US-EST-33: report a platform problem. */
public class ReportPlatformProblemStepDefs {

    private final StepDefs steps;
    private final ReportRepository reportRepository;
    private final List<Long> reportIds = new ArrayList<>();
    private Long lastReportId;

    public ReportPlatformProblemStepDefs(StepDefs steps, ReportRepository reportRepository) {
        this.steps = steps;
        this.reportRepository = reportRepository;
    }

    @When("I report a platform problem in category {string} with description {string}")
    public void reportProblem(String category, String description) throws Exception {
        submit(new JSONObject().put("reason", category).put("description", description));
    }

    @When("I report a platform problem in category {string} on page {string} with description {string}")
    public void reportProblemOnPage(String category, String page, String description) throws Exception {
        submit(new JSONObject().put("reason", category).put("pageUrl", page).put("description", description));
    }

    @When("I report a platform problem in category {string} on page {string} with a {string} screenshot of {int} KB")
    public void reportProblemWithScreenshot(String category, String page, String type, int kilobytes) throws Exception {
        submit(new JSONObject().put("reason", category).put("pageUrl", page).put("screenshot", screenshot(type, kilobytes)));
    }

    @Given("I report {int} platform problems")
    public void reportProblems(int count) throws Exception {
        for (int i = 0; i < count; i++) {
            reportProblem("BUG", "Problem " + (i + 1));
            assertEquals(201, steps.result.andReturn().getResponse().getStatus());
        }
    }

    /** The platform problem created last, for other report steps (US-EST-43). */
    Long lastPlatformProblem() {
        assertNotNull(lastReportId, "No platform problem was created");
        return lastReportId;
    }

    @Then("the response gives the reference number of my platform problem")
    public void referenceNumber() throws Exception {
        JsonNode body = steps.mapper.readTree(steps.result.andReturn().getResponse().getContentAsString());
        assertTrue(body.path("id").isNumber(), "The response has no reference number");
        assertEquals(lastReportId.longValue(), body.path("id").asLong());
    }

    @Then("my platform problem is {string} in category {string}")
    public void storedProblem(String status, String category) {
        Report report = stored();
        assertEquals(Report.Status.valueOf(status), report.getStatus());
        assertEquals(category, report.getReason());
        assertEquals(null, report.getTest());
        assertEquals(null, report.getQuestion());
    }

    @Then("my platform problem has the page {string} and a screenshot")
    public void storedPageAndScreenshot(String page) {
        Report report = stored();
        assertEquals(page, report.getPageUrl());
        assertTrue(report.getScreenshot() != null && report.getScreenshot().startsWith("data:image/png;base64,"));
    }

    @Then("the reports list contains my platform problem")
    public void listContains() throws Exception {
        assertEquals(200, steps.result.andReturn().getResponse().getStatus());
        JsonNode body = steps.mapper.readTree(steps.result.andReturn().getResponse().getContentAsString());
        boolean found = false;
        for (JsonNode item : body.path("_embedded").path("reports")) {
            found |= item.path("_links").path("self").path("href").asString().endsWith("/reports/" + lastReportId);
        }
        assertTrue(found, "The list does not contain report " + lastReportId);
    }

    // Untagged: the report tracking scenarios reuse these steps too
    @After
    public void cleanup() {
        reportRepository.deleteAllById(reportIds);
    }

    private void submit(JSONObject problem) throws Exception {
        steps.result = steps.mockMvc.perform(post("/reports")
                .contentType(MediaType.APPLICATION_JSON)
                .content(problem.toString())
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
        MockHttpServletResponse response = steps.result.andReturn().getResponse();
        String location = response.getHeader("Location");
        if (response.getStatus() == 201 && location != null) {
            lastReportId = Long.valueOf(location.substring(location.lastIndexOf('/') + 1));
            reportIds.add(lastReportId);
        }
    }

    // findAllById is not restricted by the ownership query, so it works without an authenticated user
    private Report stored() {
        assertNotNull(lastReportId, "No platform problem was created");
        var found = reportRepository.findAllById(List.of(lastReportId)).iterator();
        assertTrue(found.hasNext(), "Report " + lastReportId + " was not stored");
        return found.next();
    }

    /** A real 1x1 PNG padded to the given size, or a fake PDF. */
    private static String screenshot(String type, int kilobytes) throws Exception {
        if (!"png".equals(type)) {
            byte[] pdf = new byte[kilobytes * 1024];
            byte[] header = "%PDF-1.4\n".getBytes();
            System.arraycopy(header, 0, pdf, 0, header.length);
            return "data:application/pdf;base64," + Base64.getEncoder().encodeToString(pdf);
        }
        var output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", output);
        byte[] png = Arrays.copyOf(output.toByteArray(), Math.max(output.size(), kilobytes * 1024));
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(png);
    }
}
