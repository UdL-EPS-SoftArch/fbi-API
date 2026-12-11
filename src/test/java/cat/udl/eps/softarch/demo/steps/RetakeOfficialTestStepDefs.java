package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.config.OfficialRetakeBackfill;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class RetakeOfficialTestStepDefs {
    private static final String STUDENT = "student";
    private static final String EXAM = "Official exam";

    private final StepDefs steps;
    private final SubjectLeaderboardParticipationStepDefs participation;
    private final JdbcTemplate jdbc;
    private final OfficialRetakeBackfill backfill;
    private URI retake;

    public RetakeOfficialTestStepDefs(StepDefs steps, SubjectLeaderboardParticipationStepDefs participation,
                                      JdbcTemplate jdbc, OfficialRetakeBackfill backfill) {
        this.steps = steps;
        this.participation = participation;
        this.jdbc = jdbc;
        this.backfill = backfill;
    }

    @When("the student opens the official exam")
    public void openExam() throws Exception {
        steps.result = studentRequest(get(participation.fixtureTest(EXAM).getUri()));
    }

    @Then("the official exam progress shows {int} attempt(s) with a best score of {int} and a leaderboard score of {int}")
    public void checkProgress(int attempts, int best, int leaderboardScore) throws Exception {
        var exam = participation.fixtureTest(EXAM);
        studentRequest(get("/testAttempts/search/myProgress").param("test", exam.getUri()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tests.length()").value(1))
                .andExpect(jsonPath("$.tests[0].title").value(exam.getTitle()))
                .andExpect(jsonPath("$.tests[0].testType").value("OFFICIAL"))
                .andExpect(jsonPath("$.tests[0].attemptCount").value(attempts))
                .andExpect(jsonPath("$.tests[0].bestScore").value(best))
                .andExpect(jsonPath("$.tests[0].leaderboardScore").value(leaderboardScore));
    }

    @When("the student starts a retake of the official exam")
    public void startRetake() throws Exception {
        retake = participation.startParticipationAttempt(STUDENT, EXAM);
    }

    @Then("the new attempt is in progress and marked as practice without leaderboard credit")
    public void checkRetakeStart() throws Exception {
        assertNotEquals(participation.submittedAttemptUri("first result").getPath(), retake.getPath());
        studentRequest(get(retake)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.practice").value(true))
                .andExpect(jsonPath("$.countsForLeaderboard").value(false));
    }

    @Then("the official exam submissions appear in history under their respective types")
    public void checkHistory() {
        var first = new HistoryEntry(participation.submittedAttemptUri("first result").getPath(), 5, false, true);
        var practice = new HistoryEntry(participation.submittedAttemptUri("practice result").getPath(), 8, true, false);
        assertAll("Official exam history",
                () -> checkHistory(null, List.of(practice, first)),
                () -> checkHistory("OFFICIAL", List.of(first)),
                () -> checkHistory("PRACTICE", List.of(practice)));
    }

    @Then("the competitive correction changes only the attempt {string}")
    public void checkCorrectionAttempts(String alias) throws Exception {
        JsonNode preview = body(steps.result.andExpect(status().isCreated()));
        List<Long> changedAttempts = preview.path("changes").valueStream()
                .flatMap(change -> change.path("attempts").valueStream())
                .map(attempt -> attempt.path("attemptId").asLong())
                .toList();
        assertEquals(List.of(attemptId(alias)), changedAttempts);
    }

    @Given("the official exam submissions were stored before practice classification")
    public void useLegacySubmissions() {
        jdbc.update("""
                UPDATE test_attempt SET official_retake = NULL, counts_for_leaderboard = true
                WHERE id IN (?, ?)
                """, attemptId("first result"), attemptId("practice result"));
    }

    @When("the application classifies existing official retakes")
    public void backfillRetakes() {
        backfill.run(new DefaultApplicationArguments());
    }

    private long attemptId(String alias) {
        String path = participation.submittedAttemptUri(alias).getPath();
        return Long.parseLong(path.substring(path.lastIndexOf('/') + 1));
    }

    private void checkHistory(String type, List<HistoryEntry> expected) throws Exception {
        var request = get("/testAttempts/search/myHistory");
        if (type != null) {
            request.param("type", type);
        }
        JsonNode history = body(studentRequest(request).andExpect(status().isOk()));
        assertEquals(expected.size(), history.path("page").path("totalElements").asInt(-1));
        List<HistoryEntry> entries = history.path("_embedded").path("testAttempts").valueStream()
                .map(entry -> new HistoryEntry(
                        URI.create(entry.path("_links").path("self").path("href").asString()).getPath(),
                        entry.path("score").asInt(-1),
                        entry.path("practice").booleanValue(),
                        entry.path("countsForLeaderboard").booleanValue()))
                .toList();
        assertEquals(expected, entries);
    }

    private ResultActions studentRequest(MockHttpServletRequestBuilder request) throws Exception {
        return steps.mockMvc.perform(request.accept(MediaType.APPLICATION_JSON)
                .with(httpBasic(participation.fixtureUsername(STUDENT), "password")));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return steps.mapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private record HistoryEntry(String path, int score, boolean practice, boolean countsForLeaderboard) {}
}
