package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.SubjectRepository;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Personal best and attempt count per test (US-EST-35). */
public class PersonalBestStepDefs {
    private static final String PROGRESS = "/testAttempts/search/myProgress";

    private final StepDefs stepDefs;
    private final UserRepository userRepository;
    private final SubjectRepository subjectRepository;
    private final TestRepository testRepository;
    private final TestAttemptRepository attemptRepository;

    private final Map<String, Test> testsByTitle = new HashMap<>();
    private final List<Long> attemptIds = new ArrayList<>();
    // Attempts are stored oldest first, so the first one stored is the first submission
    private Instant nextSubmission = Instant.now().minus(1, ChronoUnit.HOURS);

    public PersonalBestStepDefs(StepDefs stepDefs, UserRepository userRepository,
                                SubjectRepository subjectRepository, TestRepository testRepository,
                                TestAttemptRepository attemptRepository) {
        this.stepDefs = stepDefs;
        this.userRepository = userRepository;
        this.subjectRepository = subjectRepository;
        this.testRepository = testRepository;
        this.attemptRepository = attemptRepository;
    }

    @Given("there is a published official test {string} in subject {string}")
    public void thereIsAPublishedOfficialTest(String title, String subjectName) {
        publishedTest(title, subjectName, Test.TestType.OFFICIAL, "admin");
    }

    @Given("there is a published custom test {string} by {string} in subject {string}")
    public void thereIsAPublishedCustomTest(String title, String author, String subjectName) {
        publishedTest(title, subjectName, Test.TestType.CUSTOM, author);
    }

    // Stored directly: grading is covered by US-EST-04, here only the stored results matter
    @Given("^the (?:student|administrator) \"([^\"]*)\" submitted \"([^\"]*)\" with scores? ([\\d, ]+)$")
    public void submittedWithScores(String username, String title, String scores) {
        for (String score : scores.split(",")) {
            TestAttempt attempt = attempt(username, title, TestAttempt.Status.SUBMITTED);
            attempt.setSubmittedAt(attempt.getStartedAt().plus(10, ChronoUnit.MINUTES));
            attempt.setScore(Integer.parseInt(score.trim()));
            attempt.setCountsForLeaderboard(countsForLeaderboard(attempt));
            save(attempt);
        }
    }

    @And("the student {string} has an attempt in progress on {string}")
    public void hasAnAttemptInProgress(String username, String title) {
        save(attempt(username, title, TestAttempt.Status.IN_PROGRESS));
    }

    @And("the student {string} has an abandoned attempt on {string}")
    public void hasAnAbandonedAttempt(String username, String title) {
        TestAttempt attempt = attempt(username, title, TestAttempt.Status.ABANDONED);
        attempt.setScore(1);
        save(attempt);
    }

    // Through the API, as the author, so the real preview flow runs
    @And("the student {string} previewed {string}")
    public void previewed(String username, String title) throws Throwable {
        AuthenticationStepDefs.currentUsername = username;
        AuthenticationStepDefs.currentPassword = "password";
        JSONObject preview = new JSONObject()
                .put("test", testsByTitle.get(title).getUri())
                .put("answers", new JSONArray());
        stepDefs.mockMvc.perform(post("/test-previews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(preview.toString())
                        .characterEncoding(StandardCharsets.UTF_8)
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print())
                .andExpect(status().isCreated());
    }

    @When("I request my progress")
    public void iRequestMyProgress() throws Throwable {
        perform(get(PROGRESS));
    }

    @When("I request my progress on {string}")
    public void iRequestMyProgressOn(String title) throws Throwable {
        perform(get(PROGRESS).param("test", testsByTitle.get(title).getUri()));
    }

    @Then("my progress contains exactly")
    public void myProgressContainsExactly(DataTable expected) throws Throwable {
        JSONArray tests = progress();
        List<Map<String, String>> rows = expected.asMaps();
        assertEquals(rows.size(), tests.length(), tests.toString());
        for (int i = 0; i < rows.size(); i++) {
            Map<String, String> row = rows.get(i);
            JSONObject actual = tests.getJSONObject(i);
            assertEquals(row.get("test"), actual.getString("title"));
            assertEquals(row.get("type"), actual.getString("testType"));
            assertEquals(Long.parseLong(row.get("attempts")), actual.getLong("attemptCount"));
            assertEquals(Integer.parseInt(row.get("best")), actual.getInt("bestScore"));
            assertEquals(row.get("leaderboard"),
                    actual.isNull("leaderboardScore") ? null : String.valueOf(actual.getInt("leaderboardScore")));
            assertEquals(Boolean.parseBoolean(row.get("competitive")), actual.getBoolean("competitive"));
        }
    }

    @Then("my progress is empty")
    public void myProgressIsEmpty() throws Throwable {
        assertEquals(0, progress().length());
    }

    @After("@US-EST-35")
    public void deleteFixtures() {
        attemptRepository.deleteAllById(attemptIds);
        testRepository.deleteAll(testsByTitle.values());
    }

    private void publishedTest(String title, String subjectName, Test.TestType type, String author) {
        Test test = new Test();
        test.setTitle(title);
        test.setSubject(subjectRepository.findByName(subjectName).getFirst());
        test.setAuthor(userRepository.findByUsername(author).orElseThrow());
        test.setTestType(type);
        test.setStatus(Test.Status.PUBLISHED);
        test.setIsPublic(true);
        test.setPublishedAt(Instant.now());
        testsByTitle.put(title, testRepository.save(test));
    }

    private TestAttempt attempt(String username, String title, TestAttempt.Status status) {
        TestAttempt attempt = new TestAttempt();
        attempt.setUser(userRepository.findByUsername(username).orElseThrow());
        attempt.setTest(testsByTitle.get(title));
        attempt.setStatus(status);
        attempt.setStartedAt(nextSubmission);
        nextSubmission = nextSubmission.plus(1, ChronoUnit.MINUTES);
        return attempt;
    }

    // Same rule the server applies on submission (TestAttemptService)
    private boolean countsForLeaderboard(TestAttempt attempt) {
        Test test = attempt.getTest();
        return attempt.getUser().getRole() == User.Role.STUDENT
                && test.getTestType() == Test.TestType.OFFICIAL
                && test.getStatus() == Test.Status.PUBLISHED
                && Boolean.TRUE.equals(test.getIsPublic());
    }

    private void save(TestAttempt attempt) {
        attemptIds.add(attemptRepository.save(attempt).getId());
    }

    private void perform(MockHttpServletRequestBuilder request) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(request
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    private JSONArray progress() throws Throwable {
        String body = stepDefs.result.andReturn().getResponse().getContentAsString();
        return new JSONObject(body).getJSONArray("tests");
    }
}
