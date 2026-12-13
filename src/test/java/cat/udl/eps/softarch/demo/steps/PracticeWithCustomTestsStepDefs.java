package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static java.util.stream.Collectors.toSet;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class PracticeWithCustomTestsStepDefs {
    private final StepDefs steps;
    private final ValidateTestGradingStepDefs grading;
    private final TestRepository tests;
    private final TestAttemptRepository attempts;
    private final UserRepository users;
    private final List<String> attemptLocations = new ArrayList<>();

    public PracticeWithCustomTestsStepDefs(StepDefs steps, ValidateTestGradingStepDefs grading,
                                          TestRepository tests, TestAttemptRepository attempts, UserRepository users) {
        this.steps = steps;
        this.grading = grading;
        this.tests = tests;
        this.attempts = attempts;
        this.users = users;
    }

    @When("I complete a practice attempt on {string}")
    public void completeAttempt(String title) throws Exception {
        attemptLocations.add(grading.submitRealAttempt(title));
    }

    @When("I retrieve the completed practice attempt")
    public void retrieveCompletedAttempt() throws Exception {
        request(get(attemptLocations.getLast()));
    }

    @Then("I can read the {int} questions and their options for {string}")
    public void readQuestionsAndOptions(int questionCount, String title) throws Exception {
        String testUri = tests.findByTitle(title).getFirst().getUri();
        request(get("/questions/search/findByTest").param("test", testUri));
        steps.result.andExpect(status().isOk()).andExpect(jsonPath("$.page.totalElements").value(questionCount));
        JSONArray questions = responseBody().getJSONObject("_embedded").getJSONArray("questions");
        for (int i = 0; i < questions.length(); i++) {
            String questionUri = questions.getJSONObject(i).getString("uri");
            request(get("/answerOptions/search/findByQuestion").param("question", questionUri));
            steps.result.andExpect(status().isOk())
                    .andExpect(jsonPath("$.page.totalElements").value(2))
                    .andExpect(jsonPath("$._embedded.answerOptions[*].isCorrect").doesNotHaveJsonPath());
        }
    }

    @Given("I have an older submitted result on {string}")
    public void existingResult(String title) {
        TestAttempt attempt = new TestAttempt();
        attempt.setTest(tests.findByTitle(title).getFirst());
        attempt.setUser(currentUser());
        attempt.setAttemptType(TestAttempt.AttemptType.REGULAR);
        attempt.setStatus(TestAttempt.Status.SUBMITTED);
        attempt.setStartedAt(Instant.parse("2025-01-01T10:00:00Z"));
        attempt.setSubmittedAt(Instant.parse("2025-01-01T10:01:00Z"));
        attempt.setScore(2);
        attemptLocations.add(attempts.save(attempt).getUri());
    }

    @When("I open my practice attempt history")
    public void openHistory() throws Exception {
        request(get("/testAttempts/search/findByUser").param("user", currentUser().getUri()));
    }

    @Then("my history contains the submitted practice results, totaling {int}")
    public void historyContainsPracticeResults(int count) throws Exception {
        steps.result.andExpect(status().isOk()).andExpect(jsonPath("$.page.totalElements").value(count));
        JSONArray entries = responseBody().getJSONObject("_embedded").getJSONArray("testAttempts");
        assertEquals(count, entries.length());

        Set<String> historyPaths = new HashSet<>();
        for (int i = 0; i < entries.length(); i++) {
            JSONObject entry = entries.getJSONObject(i);
            assertEquals("SUBMITTED", entry.getString("status"));
            assertEquals(Boolean.FALSE, entry.get("countsForLeaderboard"));
            String href = entry.getJSONObject("_links").getJSONObject("self").getString("href");
            historyPaths.add(URI.create(href).getPath());
        }
        assertEquals(count, historyPaths.size(), "Each result needs its own history entry");
        assertEquals(attemptLocations.stream().map(URI::create).map(URI::getPath).collect(toSet()), historyPaths);

        for (int i = 0; i < entries.length(); i++) {
            assertEquals(Boolean.TRUE, entries.getJSONObject(i).opt("practice"),
                    "History entry " + (i + 1) + " must expose practice: true");
        }
    }

    @Then("I have no entries on the global or subject leaderboard")
    public void noLeaderboardEntries() throws Exception {
        request(get("/leaderboards/search/findByUser").param("user", currentUser().getUri()));
        steps.result.andExpect(status().isOk());
        JSONObject embedded = responseBody().optJSONObject("_embedded");
        assertEquals(0, embedded == null ? 0 : embedded.getJSONArray("leaderboards").length(),
                "The student must have no global or subject leaderboard entries");
    }

    @Then("no attempt on {string} appears in history")
    public void noAttemptOnDraft(String title) throws Exception {
        request(get("/testAttempts/search/findByTest").param("test", tests.findByTitle(title).getFirst().getUri()));
        steps.result.andExpect(status().isOk()).andExpect(jsonPath("$.page.totalElements").value(0));
    }

    private User currentUser() {
        return users.findByUsername(AuthenticationStepDefs.currentUsername).orElseThrow();
    }

    private void request(MockHttpServletRequestBuilder request) throws Exception {
        steps.result = steps.mockMvc.perform(request.accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    private JSONObject responseBody() throws Exception {
        return new JSONObject(steps.result.andReturn().getResponse().getContentAsString());
    }
}
