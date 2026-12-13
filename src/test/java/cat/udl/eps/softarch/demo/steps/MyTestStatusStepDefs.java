package cat.udl.eps.softarch.demo.steps;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.SubjectRepository;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.json.JSONObject;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

public class MyTestStatusStepDefs {
    private static final String MY_TESTS_PATH = "/tests/search/myTests";
    private static final String LISTED_TESTS = "$._embedded.tests";
    private static final String PASSWORD = "password";

    private final StepDefs stepDefs;
    private final AuthenticationStepDefs authentication;
    private final UserRepository userRepository;
    private final SubjectRepository subjectRepository;
    private final TestRepository testRepository;
    private final TestAttemptRepository attemptRepository;
    private User author;

    public MyTestStatusStepDefs(StepDefs stepDefs, AuthenticationStepDefs authentication,
                                UserRepository userRepository, SubjectRepository subjectRepository,
                                TestRepository testRepository, TestAttemptRepository attemptRepository) {
        this.stepDefs = stepDefs;
        this.authentication = authentication;
        this.userRepository = userRepository;
        this.subjectRepository = subjectRepository;
        this.testRepository = testRepository;
        this.attemptRepository = attemptRepository;
    }

    @Given("I sign in as a custom test author with role {string}")
    public void signInAsNewAuthor(String role) {
        User user = new User();
        user.setUsername("my-tests-" + UUID.randomUUID());
        user.setEmail(user.getUsername() + "@sample.app");
        user.setPassword(PASSWORD);
        user.encodePassword();
        user.setRole(User.Role.valueOf(role));
        author = userRepository.save(user);
        signBackInAsAuthor();
    }

    @When("I sign back in as the custom test author")
    public void signBackInAsAuthor() {
        authentication.iLoginAsWithPassword(author.getUsername(), PASSWORD);
    }

    @Given("these tests are available for the My tests list")
    public void createTestFixtures(DataTable fixtures) {
        Subject subject = subject();
        User otherAuthor = userRepository.findByUsername("demo").orElseThrow();
        for (Map<String, String> row : fixtures.asMaps()) {
            Test test = new Test();
            test.setTitle(row.get("title"));
            test.setSubject(subject);
            test.setAuthor("author".equals(row.get("owner")) ? author : otherAuthor);
            test.setTestType(Test.TestType.valueOf(row.get("type")));
            test.setStatus(Test.Status.valueOf(row.get("status")));
            test.setIsPublic(Boolean.parseBoolean(row.get("public")));
            testRepository.save(test);
        }
    }

    @Given("the test {string} was withdrawn by moderation")
    public void markTestWithdrawn(String title) {
        Test test = findAuthoredTest(title);
        test.setStatus(Test.Status.WITHDRAWN);
        testRepository.save(test);
    }

    @Given("the following attempts are stored for {string}")
    public void storeAttempts(String title, DataTable table) {
        Test test = findAuthoredTest(title);
        for (Map<String, String> row : table.asMaps()) {
            TestAttempt attempt = new TestAttempt();
            attempt.setTest(test);
            attempt.setUser(author);
            attempt.setAttemptType(TestAttempt.AttemptType.valueOf(row.get("type")));
            attempt.setStatus(TestAttempt.Status.valueOf(row.get("status")));
            attempt.setStartedAt(Instant.now());
            if (attempt.getStatus() == TestAttempt.Status.SUBMITTED) {
                attempt.setSubmittedAt(Instant.now());
            }
            attemptRepository.save(attempt);
        }
    }

    @When("I open the My tests HAL summary")
    public void openMyTestsSummary() throws Exception {
        stepDefs.result = stepDefs.mockMvc.perform(get(MY_TESTS_PATH)
                .param("summary", "true")
                .accept(MediaType.parseMediaType("application/hal+json"))
                .with(AuthenticationStepDefs.authenticate()));
    }

    @When("I open My tests")
    public void openMyTests() throws Exception {
        perform(get(MY_TESTS_PATH));
    }

    @When("I filter My tests by {string} on page {int} of size {int} sorted by title")
    public void filterMyTests(String status, int page, int size) throws Exception {
        perform(get(MY_TESTS_PATH)
                .param("status", status)
                .param("page", Integer.toString(page))
                .param("size", Integer.toString(size))
                .param("sort", "title,asc"));
    }

    @When("I update my test {string} with {string}")
    public void updateAuthoredTest(String title, String body) throws Exception {
        perform(patch(findAuthoredTest(title).getUri())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    @When("I confirm the update to my test {string} with {string}")
    public void confirmUpdateToAuthoredTest(String title, String body) throws Exception {
        perform(patch(findAuthoredTest(title).getUri())
                .queryParam("confirmed", "true")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    @When("I try to create a custom test already withdrawn by moderation")
    public void createWithdrawnTest() throws Exception {
        JSONObject body = new JSONObject()
                .put("title", "Test already withdrawn")
                .put("subject", subject().getUri())
                .put("testType", "CUSTOM")
                .put("status", "WITHDRAWN")
                .put("moderationReason", "Inappropriate content");
        perform(post("/tests").contentType(MediaType.APPLICATION_JSON).content(body.toString()));
    }

    @Then("My tests has {int} matching tests")
    public void verifyTotal(int count) throws Exception {
        stepDefs.result.andExpect(jsonPath("$.page.totalElements").value(count));
    }

    @Then("My tests lists only {string} with status {string}")
    public void verifyFilteredStatuses(String titles, String status) throws Exception {
        String[] expected = titles.split(", ");
        verifyTitles(expected);
        for (String title : expected) {
            stepDefs.result.andExpect(jsonPath(testField(title, "status"), containsInAnyOrder(status)));
        }
    }

    @Then("My tests lists exactly these test statuses")
    public void verifyListedStatuses(DataTable table) throws Exception {
        List<Map<String, String>> rows = table.asMaps();
        verifyTitles(rows.stream().map(row -> row.get("title")).toArray(String[]::new));
        for (Map<String, String> row : rows) {
            String title = row.get("title");
            stepDefs.result.andExpect(jsonPath(testField(title, "status"), containsInAnyOrder(row.get("status"))));
            if (row.get("public") != null) {
                boolean isPublic = Boolean.parseBoolean(row.get("public"));
                stepDefs.result.andExpect(jsonPath(testField(title, "isPublic"), containsInAnyOrder(isPublic)));
            }
        }
    }

    @Then("My tests summaries contain exactly these tests and submitted attempt counts")
    public void verifySummary(DataTable table) throws Exception {
        List<Map<String, String>> rows = table.asMaps();
        verifyTitles(rows.stream().map(row -> row.get("title")).toArray(String[]::new));
        for (Map<String, String> row : rows) {
            String title = row.get("title");
            Test test = findAuthoredTest(title);
            stepDefs.result
                    .andExpect(jsonPath(testField(title, "submittedAttemptCount"),
                            containsInAnyOrder(Integer.parseInt(row.get("attempts")))))
                    .andExpect(jsonPath(testField(title, "subjectName"), containsInAnyOrder(subject().getName())))
                    .andExpect(jsonPath(testField(title, "updatedAt"), containsInAnyOrder(test.getUpdatedAt().toString())))
                    .andExpect(jsonPath(testField(title, "_links.self.href"),
                            containsInAnyOrder("http://localhost" + test.getUri())));
        }
    }

    @Then("My tests shows the moderation reason {string} for {string}")
    public void verifyModerationReason(String reason, String title) throws Exception {
        stepDefs.result.andExpect(jsonPath(testField(title, "moderationReason"), containsInAnyOrder(reason)));
    }

    @Then("My test {string} has stored status {string}")
    public void verifyStoredStatus(String title, String status) {
        assertEquals(Test.Status.valueOf(status), findAuthoredTest(title).getStatus());
    }

    private void verifyTitles(String... titles) throws Exception {
        stepDefs.result.andExpect(jsonPath(LISTED_TESTS + "[*].title", containsInAnyOrder(titles)));
    }

    private String testField(String title, String field) {
        return LISTED_TESTS + "[?(@.title == '" + title + "')]." + field;
    }

    private void perform(MockHttpServletRequestBuilder request) throws Exception {
        stepDefs.result = stepDefs.mockMvc.perform(request
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    private Subject subject() {
        return subjectRepository.findByName("My tests SQL").getFirst();
    }

    private Test findAuthoredTest(String title) {
        return testRepository.findByTitle(title).stream()
                .filter(test -> author.getId().equals(test.getAuthor().getId()))
                .findFirst()
                .orElseThrow();
    }
}
