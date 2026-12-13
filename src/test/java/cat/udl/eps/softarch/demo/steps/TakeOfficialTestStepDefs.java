package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.*;
import cat.udl.eps.softarch.demo.repository.*;
import io.cucumber.java.After;
import io.cucumber.java.en.*;
import org.json.*;
import org.springframework.hateoas.Link;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import java.net.URI;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

public class TakeOfficialTestStepDefs {
    private final StepDefs steps;
    private final UserRepository users;
    private final SubjectRepository subjects;
    private final TestRepository tests;
    private final QuestionRepository questions;
    private final AnswerOptionRepository options;
    private final JdbcTemplate jdbc;
    private final RecoveryTestConfiguration.MutableClock clock;
    private Test test;
    private final List<Question> items = new ArrayList<>();
    private final List<List<AnswerOption>> choices = new ArrayList<>();
    private String student;
    private String attempt;
    private String answer;
    private JSONObject reopenedAttempts;
    private List<MockHttpServletResponse> concurrentStarts;
    private String automaticSubmissionTime;
    private boolean advancedExpiryClock;

    public TakeOfficialTestStepDefs(StepDefs steps, UserRepository users, SubjectRepository subjects,
                                    TestRepository tests, QuestionRepository questions, AnswerOptionRepository options,
                                    JdbcTemplate jdbc, RecoveryTestConfiguration.MutableClock clock) {
        this.steps = steps;
        this.users = users;
        this.subjects = subjects;
        this.tests = tests;
        this.questions = questions;
        this.options = options;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    private void login(String username) {
        AuthenticationStepDefs.currentUsername = username;
        AuthenticationStepDefs.currentPassword = "password";
    }

    private MockHttpServletResponse request(MockHttpServletRequestBuilder request, JSONObject body) throws Exception {
        return steps.mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
                .content(body.toString()).with(AuthenticationStepDefs.authenticate())).andReturn().getResponse();
    }

    @Given("a published official attempt test")
    public void fixture() {
        fixture(2);
    }

    @Given("a published official attempt test with three questions")
    public void resultsFixture() {
        fixture(3);
    }

    @Given("a published official attempt test with five questions")
    public void publishableFixture() {
        fixture(5);
        tests.updateMaxScore(test.getId(), questions.sumScoresByTestId(test.getId()).intValue());
    }

    private void fixture(int questionCount) {
        fixture(questionCount, Test.TestType.OFFICIAL);
    }

    @Given("a published {word} test for resuming attempts")
    public void resumableTest(String type) {
        fixture(2, Test.TestType.valueOf(type.toUpperCase(Locale.ROOT)));
    }

    private void fixture(int questionCount, Test.TestType type) {
        student = "attempt-" + UUID.randomUUID();
        User user = new User();
        user.setUsername(student);
        user.setEmail(student + "@example.test");
        user.setPassword("password");
        user.encodePassword();
        users.save(user);
        Subject subject = new Subject();
        subject.setName("Attempt " + UUID.randomUUID());
        subject = subjects.save(subject);
        test = new Test();
        test.setTitle("Attempt " + UUID.randomUUID());
        test.setSubject(subject);
        test.setAuthor(users.findByUsername("admin").orElseThrow());
        test.setTestType(type);
        test.setStatus(Test.Status.PUBLISHED);
        test.setIsPublic(true);
        test = tests.save(test);
        for (int i = 0; i < questionCount; i++) {
            Question question = new Question();
            question.setTest(test);
            question.setQuestionText("Question " + i);
            question.setOrderIndex(i);
            question.setScore(i + 2);
            question = questions.save(question);
            items.add(question);
            List<AnswerOption> pair = new ArrayList<>();
            for (int j = 0; j < 2; j++) {
                AnswerOption option = new AnswerOption();
                option.setQuestion(question);
                option.setOptionText("Option " + j);
                option.setOrderIndex(j);
                option.setIsCorrect(j == 0);
                pair.add(options.save(option));
            }
            choices.add(pair);
        }
    }

    @When("the student starts an official attempt")
    public void start() throws Exception {
        login(student);
        MockHttpServletResponse response = startRequest();
        assertEquals(201, response.getStatus(), response.getContentAsString());
        attempt = response.getHeader("Location");
        assertNotNull(attempt);
    }

    private MockHttpServletResponse startRequest() throws Exception {
        return request(post("/testAttempts"), new JSONObject().put("test", test.getUri()));
    }

    @Then("the official attempt exposes its questions without answer keys")
    public void content() throws Exception {
        JSONObject body = new JSONObject(request(get(attempt), new JSONObject()).getContentAsString());
        assertEquals("IN_PROGRESS", body.getString("status"));
        assertEquals(2, body.getJSONArray("questionIds").length());
        assertFalse(body.has("gradingQuestions"));
        for (int i = 0; i < 2; i++) {
            assertEquals(items.get(i).getId().longValue(), body.getJSONArray("questionIds").getLong(i));
            JSONObject question = new JSONObject(request(get(items.get(i).getUri()), new JSONObject()).getContentAsString());
            assertEquals("Question " + i, question.getString("questionText"));
            for (AnswerOption option : choices.get(i)) {
                JSONObject json = new JSONObject(request(get(option.getUri()), new JSONObject()).getContentAsString());
                assertEquals(option.getOptionText(), json.getString("optionText"));
                assertFalse(json.has("isCorrect"));
                assertFalse(json.has("awardedScore"));
                JSONObject projected = new JSONObject(request(get(option.getUri()).param("projection", "answerKey"), new JSONObject()).getContentAsString());
                assertTrue(!projected.has("isCorrect") || projected.isNull("isCorrect"));
            }
        }
    }

    @When("the student saves and changes an official answer")
    public void changeAnswer() throws Exception {
        JSONObject data = new JSONObject().put("attempt", attempt).put("question", items.get(0).getUri())
                .put("selectedOption", choices.get(0).get(1).getUri());
        MockHttpServletResponse created = request(post("/answerAttempts"), data);
        assertEquals(201, created.getStatus(), created.getContentAsString());
        answer = created.getHeader("Location");
        assertSelection(choices.get(0).get(1));
        MockHttpServletResponse changed = request(patch(answer), new JSONObject().put("selectedOption", choices.get(0).get(0).getUri()));
        assertEquals(200, changed.getStatus(), changed.getContentAsString());
    }

    private void assertSelection(AnswerOption option) throws Exception {
        MockHttpServletResponse response = request(get(answer + "/selectedOption"), new JSONObject());
        assertEquals(200, response.getStatus(), response.getContentAsString());
        assertEquals(option.getOptionText(), new JSONObject(response.getContentAsString()).getString("optionText"));
    }

    @Then("the changed official answer is saved once")
    public void saved() throws Exception {
        assertSelection(choices.get(0).get(0));
        MockHttpServletResponse response = request(get("/answerAttempts/search/findByAttempt").param("attempt", attempt), new JSONObject());
        assertEquals(200, response.getStatus());
        assertEquals(1, new JSONObject(response.getContentAsString()).getJSONObject("page").getInt("totalElements"));
    }

    @When("the student answers the second official question")
    public void answerSecond() throws Exception {
        MockHttpServletResponse response = request(post("/answerAttempts"), new JSONObject().put("attempt", attempt)
                .put("question", items.get(1).getUri()).put("selectedOption", choices.get(1).get(1).getUri()));
        assertEquals(201, response.getStatus(), response.getContentAsString());
    }

    @When("the student answers the second official question and submits")
    public void answerAndSubmit() throws Exception { answerSecond(); submit(); }

    private void submit() throws Exception {
        login(student);
        MockHttpServletResponse response = request(patch(attempt), new JSONObject().put("status", "SUBMITTED"));
        assertEquals(200, response.getStatus(), response.getContentAsString());
    }

    @Then("the official result has score 2 with one correct answer, one incorrect answer and {int} unanswered")
    public void result(int unanswered) throws Exception {
        login(student);
        JSONObject json = new JSONObject(request(get(attempt), new JSONObject()).getContentAsString());
        assertEquals("SUBMITTED", json.getString("status"));
        assertEquals(2, json.getInt("score"));
        assertEquals(1, json.getInt("correctCount"));
        assertEquals(1, json.getInt("incorrectCount"));
        assertEquals(unanswered, json.getInt("unansweredCount"));
    }

    private void status(String status) throws Exception {
        login("admin");
        var update = patch(test.getUri());
        if ("WITHDRAWN".equals(status)) {
            update.queryParam("confirmed", "true");
        }
        MockHttpServletResponse response = request(update, new JSONObject().put("status", status));
        assertEquals(200, response.getStatus(), response.getContentAsString());
    }

    @When("the official test is withdrawn and the student submits")
    public void withdraw() throws Exception { status("WITHDRAWN"); submit(); }

    @When("the official test is republished")
    public void republish() throws Exception { status("PUBLISHED"); }

    private void leaderboard(boolean present) throws Exception {
        login(student);
        String uri = "/leaderboards/search/findByUser";
        MockHttpServletResponse response = request(get(uri).param("user", users.findByUsername(student).orElseThrow().getUri()), new JSONObject());
        assertEquals(200, response.getStatus(), response.getContentAsString());
        JSONObject json = new JSONObject(response.getContentAsString());
        JSONArray entries = json.optJSONObject("_embedded") == null ? new JSONArray() : json.getJSONObject("_embedded").getJSONArray("leaderboards");
        if (!present) { assertEquals(0, entries.length()); return; }
        assertEquals(2, entries.length());
        for (int i = 0; i < entries.length(); i++) assertEquals(2, entries.getJSONObject(i).getInt("score"));
    }

    @Then("the official attempt has no active leaderboard contribution")
    public void absent() throws Exception { leaderboard(false); }

    @Then("the official attempt contributes 2 points to both leaderboards")
    public void present() throws Exception { leaderboard(true); }
    private MockHttpServletResponse firstConfirmation;
    private MockHttpServletResponse secondConfirmation;

    @Given("a {} starts a confirmation attempt with one answer")
    public void confirmationAttempt(String role) throws Exception {
        if (role.equals("admin")) student = "admin";
        start();
        changeAnswer();
    }

    @Given("a {} answers two questions of the results attempt")
    public void answerResultsAttempt(String role) throws Exception {
        confirmationAttempt(role);
        answerSecond();
    }

    @When("I retrieve the results attempt")
    public void retrieveResultsAttempt() throws Exception {
        retrieveResultsAttempt(attempt);
    }

    @When("the test author changes the score of the first results question to {int}")
    public void changeResultsQuestionScore(int score) throws Exception {
        login("admin");
        MockHttpServletResponse response = request(patch(items.getFirst().getUri()), new JSONObject().put("score", score));
        assertEquals(200, response.getStatus(), response.getContentAsString());
        assertEquals(score, new JSONObject(response.getContentAsString()).getInt("score"));
    }

    @When("the owner opens the results attempt from their history")
    public void openResultsFromHistory() throws Exception {
        login(student);
        String ownerUri = users.findByUsername(student).orElseThrow().getUri();
        MockHttpServletResponse history = request(
                get("/testAttempts/search/findByUser").param("user", ownerUri), new JSONObject());
        assertEquals(200, history.getStatus(), history.getContentAsString());
        JSONObject body = new JSONObject(history.getContentAsString());
        assertEquals(1, body.getJSONObject("page").getInt("totalElements"));
        JSONObject entry = body.getJSONObject("_embedded").getJSONArray("testAttempts").getJSONObject(0);
        retrieveResultsAttempt(entry.getJSONObject("_links").getJSONObject("self").getString("href"));
    }

    private void retrieveResultsAttempt(String uri) throws Exception {
        steps.result = steps.mockMvc.perform(get(uri).accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @Then("the results summary has {int} of {int} points with one correct, one incorrect and {int} unanswered")
    public void resultsSummary(int score, int maxScore, int unanswered) throws Exception {
        steps.result.andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.score").value(score))
                .andExpect(jsonPath("$.correctCount").value(1))
                .andExpect(jsonPath("$.incorrectCount").value(1))
                .andExpect(jsonPath("$.unansweredCount").value(unanswered))
                .andExpect(jsonPath("$.maxScore").value(maxScore));
    }

    @Then("the confirmation attempt has one answered and one unanswered question")
    public void confirmationSummary() throws Exception {
        JSONObject body = new JSONObject(request(get(attempt), new JSONObject()).getContentAsString());
        assertEquals("IN_PROGRESS", body.getString("status"));
        assertEquals(2, body.getJSONArray("questionIds").length());
        saved();
    }

    @Then("the saved confirmation answer can be changed")
    public void changeConfirmationAnswer() throws Exception {
        MockHttpServletResponse response = request(patch(answer), new JSONObject().put("selectedOption", choices.get(0).get(1).getUri()));
        assertEquals(200, response.getStatus(), response.getContentAsString());
        assertSelection(choices.get(0).get(1));
    }

    @When("the confirmation attempt is submitted")
    public void submitConfirmation() throws Exception {
        firstConfirmation = request(patch(attempt), new JSONObject().put("status", "SUBMITTED"));
        assertEquals(200, firstConfirmation.getStatus(), firstConfirmation.getContentAsString());
    }

    private void assertConfirmationResult(JSONObject body) throws JSONException {
        assertEquals("SUBMITTED", body.getString("status"));
        assertEquals(2, body.getInt("score"));
        assertEquals(1, body.getInt("correctCount"));
        assertEquals(0, body.getInt("incorrectCount"));
        assertEquals(1, body.getInt("unansweredCount"));
        assertFalse(body.isNull("submittedAt"));
    }

    @Then("the confirmation attempt is graded and locked")
    public void confirmationLocked() throws Exception {
        JSONObject before = new JSONObject(request(get(attempt), new JSONObject()).getContentAsString());
        assertConfirmationResult(before);
        assertEquals(409, request(patch(answer), new JSONObject().put("selectedOption", choices.get(0).get(1).getUri())).getStatus());
        assertEquals(409, request(patch(attempt), new JSONObject().put("status", "ABANDONED")).getStatus());
        assertSelection(choices.get(0).get(0));
        JSONObject after = new JSONObject(request(get(attempt), new JSONObject()).getContentAsString());
        assertConfirmationResult(after);
        assertEquals(before.getString("submittedAt"), after.getString("submittedAt"));
    }

    @When("the confirmation request is repeated")
    public void repeatConfirmation() throws Exception {
        secondConfirmation = request(patch(attempt), new JSONObject().put("status", "SUBMITTED"));
    }

    @When("two confirmation requests are sent concurrently")
    public void concurrentConfirmations() throws Exception {
        var responses = runConcurrently(() -> request(patch(attempt), new JSONObject().put("status", "SUBMITTED")));
        firstConfirmation = responses.getFirst();
        secondConfirmation = responses.getLast();
    }

    private List<MockHttpServletResponse> runConcurrently(Callable<MockHttpServletResponse> request) throws Exception {
        var start = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<MockHttpServletResponse> task = () -> {
                start.await(5, TimeUnit.SECONDS);
                return request.call();
            };
            var first = executor.submit(task);
            var second = executor.submit(task);
            return List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
        }
    }

    @Then("both confirmations return the same graded attempt")
    public void sameConfirmation() throws Exception {
        assertEquals(200, firstConfirmation.getStatus(), firstConfirmation.getContentAsString());
        assertEquals(200, secondConfirmation.getStatus(), secondConfirmation.getContentAsString());
        JSONObject first = new JSONObject(firstConfirmation.getContentAsString());
        JSONObject second = new JSONObject(secondConfirmation.getContentAsString());
        assertConfirmationResult(first);
        assertConfirmationResult(second);
        assertEquals(first.getString("submittedAt"), second.getString("submittedAt"));
        assertEquals(first.getJSONObject("_links").getJSONObject("self").getString("href"),
                second.getJSONObject("_links").getJSONObject("self").getString("href"));
        JSONObject answers = new JSONObject(request(get("/answerAttempts/search/findByAttempt").param("attempt", attempt), new JSONObject()).getContentAsString());
        assertEquals(2, answers.getJSONObject("page").getInt("totalElements"));
        JSONObject attempts = new JSONObject(request(get("/testAttempts/search/findByTest").param("test", test.getUri()), new JSONObject()).getContentAsString());
        assertEquals(1, attempts.getJSONObject("page").getInt("totalElements"));
    }

    @When("the student reopens the test")
    public void reopenTest() throws Exception {
        login(student);
        reopenedAttempts = readJson(get("/testAttempts/search/findByTest").param("test", test.getUri()));
    }

    @Then("the original attempt is still in progress with the latest saved selection")
    public void resumedAttempt() throws Exception {
        String discoveredAttempt = assertOnlyOpenAttempt();
        JSONObject answers = readJson(get("/answerAttempts/search/findByAttempt").param("attempt", discoveredAttempt));
        assertEquals(1, answers.getJSONObject("page").getInt("totalElements"));
        JSONObject savedAnswer = answers.getJSONObject("_embedded").getJSONArray("answerAttempts").getJSONObject(0);
        JSONObject question = readJson(get(link(savedAnswer, "question")));
        JSONObject selection = readJson(get(link(savedAnswer, "selectedOption")));
        assertEquals(items.getFirst().getUri(), URI.create(link(question, "self")).getPath());
        assertEquals(choices.getFirst().getFirst().getUri(), URI.create(link(selection, "self")).getPath());
    }

    @When("the student sends two concurrent start requests for the test")
    public void concurrentStarts() throws Exception {
        login(student);
        concurrentStarts = runConcurrently(this::startRequest);
    }

    @Then("one start succeeds and the other conflicts")
    public void onlyOneStartSucceeds() {
        var statuses = concurrentStarts.stream().map(MockHttpServletResponse::getStatus).sorted().toList();
        assertEquals(List.of(201, 409), statuses);
        attempt = concurrentStarts.stream().filter(response -> response.getStatus() == 201)
                .findFirst().orElseThrow().getHeader("Location");
        assertNotNull(attempt);
    }

    @Then("the successful start is the only open attempt")
    public void successfulStartIsOnlyOpenAttempt() throws Exception {
        reopenTest();
        assertOnlyOpenAttempt();
    }

    private String assertOnlyOpenAttempt() throws JSONException {
        assertEquals(1, reopenedAttempts.getJSONObject("page").getInt("totalElements"));
        JSONObject entry = reopenedAttempts.getJSONObject("_embedded").getJSONArray("testAttempts").getJSONObject(0);
        assertEquals("IN_PROGRESS", entry.getString("status"));
        String discoveredAttempt = link(entry, "self");
        assertEquals(URI.create(attempt).getPath(), URI.create(discoveredAttempt).getPath());
        return discoveredAttempt;
    }

    @When("the student submits the open attempt")
    public void submitOpenAttempt() throws Exception {
        submit();
    }

    @Then("the student can start a new attempt on the same test")
    public void startAfterSubmission() throws Exception {
        String submittedAttempt = attempt;
        start();
        assertNotEquals(submittedAttempt, attempt);
        assertEquals("IN_PROGRESS", readJson(get(attempt)).getString("status"));
    }

    @Then("the open attempt and its saved answer have no grade")
    public void attemptHasNoGrade() throws Exception {
        JSONObject openAttempt = readJson(get(attempt));
        assertEquals("IN_PROGRESS", openAttempt.getString("status"));
        assertTrue(openAttempt.isNull("score"));
        assertTrue(openAttempt.isNull("submittedAt"));
        JSONObject ungradedAnswer = readJson(get(answer));
        assertTrue(ungradedAnswer.isNull("isCorrect"));
        assertTrue(ungradedAnswer.isNull("awardedScore"));
    }

    @Given("the open attempt is one second short of seven days with a recently edited answer")
    public void ageOpenAttempt() {
        // HTTP writes use wall time today. Align the stored timestamps with the test clock.
        var now = clock.instant();
        assertEquals(1, jdbc.update("UPDATE test_attempt SET started_at = ? WHERE id = ?",
                Timestamp.from(now.minus(Duration.ofDays(7)).plusSeconds(1)), resourceId(attempt)));
        assertEquals(1, jdbc.update("UPDATE answer_attempt SET answered_at = ? WHERE id = ?",
                Timestamp.from(now), resourceId(answer)));
    }

    @When("one second elapses for the open attempt")
    public void advanceExpiryClock() {
        clock.advanceSeconds(1);
        advancedExpiryClock = true;
    }

    @After("@us-est-45")
    public void restoreExpiryClock() {
        if (advancedExpiryClock) {
            clock.advanceSeconds(-1);
        }
    }

    @When("the scheduled attempt expiry runs")
    public void runAttemptExpiry() {
        var scheduler = steps.wac.getBean(ScheduledAnnotationBeanPostProcessor.class);
        scheduler.getScheduledTasks().stream()
                .map(task -> task.getTask())
                .filter(task -> task.toString().endsWith(".expireUnfinishedAttempts"))
                .findFirst().orElseThrow(() -> new AssertionError("Missing scheduled expireUnfinishedAttempts task"))
                .getRunnable().run();
    }

    @Then("the expired attempt is graded using the last saved selection")
    public void automaticallySubmitted() throws Exception {
        JSONObject result = readJson(get(attempt));
        assertConfirmationResult(result);
        assertSelection(choices.getFirst().getFirst());
        automaticSubmissionTime = result.getString("submittedAt");
        assertEquals(clock.instant(), Instant.parse(automaticSubmissionTime));
    }

    @Then("the automatic submission result and timestamp are unchanged")
    public void automaticSubmissionUnchanged() throws Exception {
        JSONObject result = readJson(get(attempt));
        assertConfirmationResult(result);
        assertEquals(automaticSubmissionTime, result.getString("submittedAt"));
    }

    private JSONObject readJson(MockHttpServletRequestBuilder builder) throws Exception {
        MockHttpServletResponse response = request(builder, new JSONObject());
        assertEquals(200, response.getStatus(), response.getContentAsString());
        return new JSONObject(response.getContentAsString());
    }

    private String link(JSONObject resource, String relation) throws JSONException {
        String href = resource.getJSONObject("_links").getJSONObject(relation).getString("href");
        return Link.of(href).expand().getHref();
    }

    private long resourceId(String uri) {
        String path = URI.create(uri).getPath();
        return Long.parseLong(path.substring(path.lastIndexOf('/') + 1));
    }
}
