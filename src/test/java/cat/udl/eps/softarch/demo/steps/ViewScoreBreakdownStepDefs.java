package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Leaderboard;
import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.LeaderboardRepository;
import cat.udl.eps.softarch.demo.repository.SubjectRepository;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.LeaderboardService;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** US-EST-36: private subject and global score breakdown. */
public class ViewScoreBreakdownStepDefs {

    private final StepDefs steps;
    private final SubjectRepository subjectRepository;
    private final TestRepository testRepository;
    private final TestAttemptRepository attemptRepository;
    private final UserRepository userRepository;
    private final LeaderboardRepository leaderboardRepository;
    private final LeaderboardService leaderboardService;

    private final Map<String, Subject> subjects = new LinkedHashMap<>();
    private final Map<String, Test> tests = new LinkedHashMap<>();
    private final List<Test> practiceTests = new ArrayList<>();
    private final List<TestAttempt> attempts = new ArrayList<>();
    // Submissions are spaced out so "first submitted" is unambiguous, and recent so they fall in the active period
    private Instant clock = Instant.now().minusSeconds(3600);

    public ViewScoreBreakdownStepDefs(StepDefs steps, SubjectRepository subjectRepository, TestRepository testRepository,
                                      TestAttemptRepository attemptRepository, UserRepository userRepository,
                                      LeaderboardRepository leaderboardRepository, LeaderboardService leaderboardService) {
        this.steps = steps;
        this.subjectRepository = subjectRepository;
        this.testRepository = testRepository;
        this.attemptRepository = attemptRepository;
        this.userRepository = userRepository;
        this.leaderboardRepository = leaderboardRepository;
        this.leaderboardService = leaderboardService;
    }

    @Given("these published official tests exist for the breakdown")
    public void officialTestsExist(DataTable table) {
        for (Map<String, String> row : table.asMaps()) {
            Subject subject = subjects.computeIfAbsent(row.get("subject"), this::newSubject);
            tests.put(row.get("test"), newTest(subject, row.get("test"), Test.TestType.OFFICIAL));
        }
    }

    @Given("{string} submitted these official attempts in order")
    public void submittedAttempts(String username, DataTable table) {
        User user = user(username);
        for (Map<String, String> row : table.asMaps()) {
            attempt(tests.get(row.get("test")), user, TestAttempt.Status.SUBMITTED, Integer.parseInt(row.get("score")));
        }
        leaderboardService.recalculateAll();
    }

    @Given("the official test {string} is withdrawn")
    public void withdraw(String title) {
        Test test = tests.get(title);
        test.setStatus(Test.Status.WITHDRAWN);
        tests.put(title, testRepository.save(test));
        leaderboardService.recalculateAll();
    }

    @Given("{string} has an official attempt in progress on {string}")
    public void attemptInProgress(String username, String title) {
        attempt(tests.get(title), user(username), TestAttempt.Status.IN_PROGRESS, 100);
        leaderboardService.recalculateAll();
    }

    @Given("{string} submitted a practice test in {string} with score {int}")
    public void practiceAttempt(String username, String subjectName, int score) {
        Test practice = newTest(subjects.get(subjectName), "Practice " + subjectName, Test.TestType.CUSTOM);
        practiceTests.add(practice);
        attempt(practice, user(username), TestAttempt.Status.SUBMITTED, score);
        leaderboardService.recalculateAll();
    }

    @When("I request the score breakdown of {string}")
    public void requestBreakdown(String username) throws Exception {
        steps.result = steps.mockMvc.perform(get("/users/{id}/scoreBreakdown", user(username).getId())
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @Then("the breakdown of subject {string} contains")
    public void subjectContains(String subjectName, DataTable table) throws Exception {
        JsonNode items = subject(subjectName).path("tests");
        List<Map<String, String>> expected = table.asMaps();
        assertEquals(expected.size(), items.size(), "Number of tests in " + subjectName);
        for (int i = 0; i < expected.size(); i++) {
            Map<String, String> row = expected.get(i);
            JsonNode item = items.get(i);
            assertEquals(row.get("test"), item.path("title").asString());
            assertEquals(Integer.parseInt(row.get("countedScore")), item.path("countedScore").asInt());
            assertEquals(Boolean.parseBoolean(row.get("counting")), item.path("counting").asBoolean());
        }
    }

    @Then("the breakdown subject total of {string} is {int}")
    public void subjectTotal(String subjectName, int total) throws Exception {
        assertEquals(total, subject(subjectName).path("total").asInt());
    }

    @Then("the breakdown global total is {int}")
    public void globalTotal(int total) throws Exception {
        assertEquals(total, body().path("globalTotal").asInt());
    }

    @Then("the breakdown has no subjects")
    public void noSubjects() throws Exception {
        assertEquals(0, body().path("subjects").size());
    }

    @Then("each breakdown subject total matches {string} in that subject leaderboard")
    public void subjectTotalsMatchLeaderboards(String username) throws Exception {
        assertEquals(200, steps.result.andReturn().getResponse().getStatus());
        JsonNode items = body().path("subjects");
        assertTrue(items.size() > 0, "The breakdown has no subjects");
        for (JsonNode item : items) {
            Leaderboard entry = leaderboardEntry(username, Leaderboard.LeaderboardType.SUBJECT, item.path("subjectId").asLong())
                    .orElseThrow(() -> new AssertionError("No subject leaderboard entry for " + item.path("subjectName")));
            assertEquals(entry.getScore().intValue(), item.path("total").asInt());
        }
    }

    @Then("the breakdown global total matches {string} in the global leaderboard")
    public void globalTotalMatchesLeaderboard(String username) throws Exception {
        Leaderboard entry = leaderboardEntry(username, Leaderboard.LeaderboardType.GLOBAL, null)
                .orElseThrow(() -> new AssertionError("No global leaderboard entry"));
        assertEquals(entry.getScore().intValue(), body().path("globalTotal").asInt());
    }

    @After("@US-EST-36")
    public void cleanup() {
        attemptRepository.deleteAll(attempts);
        // Removes the leaderboard entries that only these attempts produced
        leaderboardService.recalculateAll();
        testRepository.deleteAll(practiceTests);
        testRepository.deleteAll(tests.values());
        subjectRepository.deleteAll(subjects.values());
    }

    private Subject newSubject(String name) {
        Subject subject = new Subject();
        subject.setName(name);
        return subjectRepository.save(subject);
    }

    private Test newTest(Subject subject, String title, Test.TestType type) {
        Test test = new Test();
        test.setSubject(subject);
        test.setTitle(title);
        test.setTestType(type);
        test.setStatus(Test.Status.PUBLISHED);
        test.setIsPublic(true);
        return testRepository.save(test);
    }

    private void attempt(Test test, User user, TestAttempt.Status status, int score) {
        clock = clock.plusSeconds(60);
        TestAttempt attempt = new TestAttempt();
        attempt.setTest(test);
        attempt.setUser(user);
        attempt.setStatus(status);
        attempt.setStartedAt(clock.minusSeconds(30));
        attempt.setAttemptNumber((int) attempts.stream()
                .filter(a -> a.getTest().getId().equals(test.getId()) && a.getUser().getId().equals(user.getId()))
                .count() + 1);
        if (status == TestAttempt.Status.SUBMITTED) {
            attempt.setScore(score);
            attempt.setDurationSeconds(30);
            attempt.setSubmittedAt(clock);
            attempt.setCountsForLeaderboard(true);
        }
        attempts.add(attemptRepository.save(attempt));
    }

    private User user(String username) {
        return userRepository.findByUsername(username).orElseThrow();
    }

    private Optional<Leaderboard> leaderboardEntry(String username, Leaderboard.LeaderboardType type, Long subjectId) {
        Long userId = user(username).getId();
        return leaderboardRepository.listAllForRecalculation().stream()
                .filter(entry -> entry.getUser().getId().equals(userId) && entry.getLeaderboardType() == type)
                .filter(entry -> subjectId == null || (entry.getSubject() != null && entry.getSubject().getId().equals(subjectId)))
                .findFirst();
    }

    private JsonNode body() throws Exception {
        return steps.mapper.readTree(steps.result.andReturn().getResponse().getContentAsString());
    }

    private JsonNode subject(String subjectName) throws Exception {
        assertEquals(200, steps.result.andReturn().getResponse().getStatus());
        for (JsonNode item : body().path("subjects")) {
            if (subjectName.equals(item.path("subjectName").asString())) {
                return item;
            }
        }
        throw new AssertionError("Subject " + subjectName + " is missing from the breakdown");
    }
}
