package cat.udl.eps.softarch.demo.steps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

import cat.udl.eps.softarch.demo.repository.TestRepository;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.http.MediaType;

public class OfficialTestStatusStepDefs {
    private final StepDefs stepDefs;
    private final TestRepository testRepository;

    public OfficialTestStatusStepDefs(StepDefs stepDefs, TestRepository testRepository) {
        this.stepDefs = stepDefs;
        this.testRepository = testRepository;
    }

    @When("I withdraw the official test {string} confirming it")
    public void iWithdrawTheOfficialTest(String title) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                        patch(testRepository.findByTitle(title).getFirst().getUri())
                                .queryParam("confirmed", "true")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\": \"WITHDRAWN\"}")
                                .accept(MediaType.APPLICATION_JSON)
                                .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @When("I list the official tests")
    public void iListTheOfficialTests() throws Throwable {
        list("/tests/search/officialByStatus");
    }

    @When("I list the official tests with status {string}")
    public void iListTheOfficialTestsWithStatus(String status) throws Throwable {
        list("/tests/search/officialByStatus?status=" + status);
    }

    @When("I list the official tests sorted by last change")
    public void iListTheOfficialTestsSortedByLastChange() throws Throwable {
        list("/tests/search/officialByStatus?sort=updatedAt,desc");
    }

    @When("I open the status history of the test {string}")
    public void iOpenTheStatusHistory(String title) throws Throwable {
        String target = testRepository.findByTitle(title).getFirst().getUri();
        list("/auditEntries/search/statusHistory?target=" + target);
    }

    @Then("The official tests listed with their status are {string}")
    public void theOfficialTestsListed(String expected) throws Exception {
        JSONArray tests = embedded("tests");
        List<String> listed = new ArrayList<>();
        for (int i = 0; i < tests.length(); i++) {
            JSONObject test = tests.getJSONObject(i);
            listed.add(test.getString("title") + ":" + test.getString("status"));
        }
        assertEquals(expected, String.join(", ", listed));
    }

    @Then("The status history is {string} by {string} with a date")
    public void theStatusHistoryIs(String expected, String admin) throws Exception {
        JSONArray entries = embedded("auditEntries");
        List<String> actions = new ArrayList<>();
        for (int i = 0; i < entries.length(); i++) {
            JSONObject entry = entries.getJSONObject(i);
            actions.add(entry.getString("action"));
            assertEquals(admin, entry.getString("actor"));
            assertFalse(entry.getString("occurredAt").isBlank());
        }
        assertEquals(expected, String.join(", ", actions));
    }

    private JSONArray embedded(String rel) throws Exception {
        String body = stepDefs.result.andReturn().getResponse().getContentAsString();
        return new JSONObject(body).getJSONObject("_embedded").getJSONArray(rel);
    }

    private void list(String uri) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(get(java.net.URI.create(uri))
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }
}
