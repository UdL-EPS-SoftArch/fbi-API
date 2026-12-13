package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.AttemptQuestion;
import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.SubjectRepository;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class TestHistoryStepDefs {
    private static final String HISTORY = "/testAttempts/search/myHistory";
    private static final String PASSWORD = "password";
    private static final Instant OFFICIAL_SUBMISSION = Instant.parse("2025-03-01T10:00:00Z");
    private static final Instant PRACTICE_SUBMISSION = Instant.parse("2025-03-03T10:00:00Z");

    private final StepDefs steps;
    private final AuthenticationStepDefs authentication;
    private final UserRepository users;
    private final SubjectRepository subjects;
    private final TestRepository tests;
    private final TestAttemptRepository attempts;
    private final Map<String, Subject> historySubjects = new HashMap<>();
    private final List<Long> testIds = new ArrayList<>();
    private final List<Long> attemptIds = new ArrayList<>();
    private User student;
    private Test officialExam;

    public TestHistoryStepDefs(StepDefs steps, AuthenticationStepDefs authentication,
                               UserRepository users, SubjectRepository subjects,
                               TestRepository tests, TestAttemptRepository attempts) {
        this.steps = steps;
        this.authentication = authentication;
        this.users = users;
        this.subjects = subjects;
        this.tests = tests;
        this.attempts = attempts;
    }

    @Given("a student has a submitted official exam in their test history")
    public void seedOfficialHistory() {
        createStudent();
        createOfficialResult();
    }

    @Given("a student has a newer practice result recorded before an older official result")
    public void seedMixedHistory() {
        createStudent();
        Test practice = publishedTest("Practice quiz", "Databases", Test.TestType.CUSTOM, student);
        TestAttempt practiceResult = submittedAttempt(practice, student, PRACTICE_SUBMISSION, 7, 3, 2);
        practiceResult.setStartedAt(OFFICIAL_SUBMISSION.minus(1, ChronoUnit.DAYS));
        saveAttempt(practiceResult);
        createOfficialResult();
    }

    @Given("a student has submitted attempts across subjects, dates and test types")
    public void seedFilterableHistory() {
        seedMixedHistory();
        User admin = users.findByUsername("admin").orElseThrow();
        Instant middleSubmission = OFFICIAL_SUBMISSION.plus(1, ChronoUnit.DAYS);
        saveAttempt(submittedAttempt(
                publishedTest("Earlier official exam", "Architecture", Test.TestType.OFFICIAL, admin),
                student, OFFICIAL_SUBMISSION.minus(1, ChronoUnit.HOURS), 2, 1, 1));
        saveAttempt(submittedAttempt(
                publishedTest("Architecture practice", "Architecture", Test.TestType.CUSTOM, student),
                student, middleSubmission, 2, 1, 1));
        saveAttempt(submittedAttempt(
                publishedTest("Databases official exam", "Databases", Test.TestType.OFFICIAL, admin),
                student, middleSubmission.plus(1, ChronoUnit.HOURS), 2, 1, 1));
        saveAttempt(submittedAttempt(
                publishedTest("Follow-up official exam", "Architecture", Test.TestType.OFFICIAL, admin),
                student, PRACTICE_SUBMISSION.plus(1, ChronoUnit.HOURS), 2, 1, 1));
        saveAttempt(submittedAttempt(
                publishedTest("Later official exam", "Architecture", Test.TestType.OFFICIAL, admin),
                student, PRACTICE_SUBMISSION.plus(1, ChronoUnit.DAYS), 2, 1, 1));
    }

    @Given("the student has two unfinished attempts")
    public void seedUnfinishedAttempts() {
        for (TestAttempt.Status status : List.of(TestAttempt.Status.IN_PROGRESS, TestAttempt.Status.ABANDONED)) {
            TestAttempt attempt = new TestAttempt();
            attempt.setTest(officialExam);
            attempt.setUser(student);
            attempt.setStatus(status);
            attempt.setStartedAt(PRACTICE_SUBMISSION);
            saveAttempt(attempt);
        }
    }

    @Given("another student has submitted the official exam")
    public void seedAnotherStudentsResult() {
        User other = users.findByUsername("demo").orElseThrow();
        saveAttempt(submittedAttempt(officialExam, other, PRACTICE_SUBMISSION, 4, 2, 0));
    }

    @Given("the administrator withdraws the official exam after submission")
    public void withdrawExam() throws Exception {
        authentication.iLoginAsWithPassword("admin", PASSWORD);
        request(patch(officialExam.getUri()).queryParam("confirmed", "true").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"status": "WITHDRAWN"}
                        """));
        steps.result.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("WITHDRAWN"));
    }

    @Given("the official exam is published again")
    public void republishExam() {
        Test exam = tests.findStoredContent(officialExam.getId()).orElseThrow();
        exam.setStatus(Test.Status.PUBLISHED);
        tests.save(exam);
    }

    @Then("the attempt and its review are marked as withdrawn: {word}")
    public void verifyWithdrawnLabel(String expected) throws Exception {
        boolean withdrawn = Boolean.parseBoolean(expected);
        loginAsStudent();
        requestOwnHistory();
        String attempt = resultLink(historyEntries(responseBody()).getJSONObject(0));
        request(get(attempt));
        steps.result.andExpect(status().isOk())
                .andExpect(jsonPath("$.withdrawn").value(withdrawn))
                .andExpect(jsonPath("$.countsForLeaderboard").value(!withdrawn))
                .andExpect(jsonPath("$.score").value(2));
        request(get(attempt + "/review"));
        steps.result.andExpect(status().isOk())
                .andExpect(jsonPath("$.withdrawn").value(withdrawn))
                .andExpect(jsonPath("$.questions.length()").value(3));
    }

    @Then("the student cannot open or retake the official exam")
    public void verifyExamUnavailable() throws Exception {
        loginAsStudent();
        request(get(officialExam.getUri()));
        steps.result.andExpect(status().isNotFound());
        long attemptsBefore = attempts.count();
        request(post("/testAttempts").contentType(MediaType.APPLICATION_JSON)
                .content("{\"test\": \"" + officialExam.getUri() + "\"}"));
        // The withdrawn test is not visible to the student, so its URI cannot even be resolved
        steps.result.andExpect(status().isBadRequest());
        assertEquals(attemptsBefore, attempts.count());
    }

    @When("the student opens their test history")
    public void openHistory() throws Exception {
        loginAsStudent();
        requestOwnHistory();
    }

    @When("I request my test history")
    public void requestOwnHistory() throws Exception {
        request(get(HISTORY));
    }

    @When("the student opens page {int} of their test history with {int} result per page")
    public void openHistoryPage(int page, int size) throws Exception {
        loginAsStudent();
        request(get(HISTORY).param("page", Integer.toString(page)).param("size", Integer.toString(size)));
    }

    @When("the student filters their test history with")
    public void filterHistory(DataTable filters) throws Exception {
        loginAsStudent();
        MockHttpServletRequestBuilder historyRequest = get(HISTORY);
        for (Map.Entry<String, String> filter : filters.asMap().entrySet()) {
            String name = filter.getKey();
            String value = filter.getValue();
            historyRequest.param(name, "subject".equals(name) ? historySubjects.get(value).getUri() : value);
        }
        request(historyRequest);
    }

    @When("the student requests their test history by user URI")
    public void openOwnHistoryByUri() throws Exception {
        loginAsStudent();
        requestStudentHistoryByUri();
    }

    @When("I request the student's test history by user URI")
    public void requestStudentHistoryByUri() throws Exception {
        request(get(HISTORY).param("user", student.getUri()));
    }

    @When("the student follows the first test history result link")
    public void followHistoryResult() throws Exception {
        request(get(resultLink(historyEntries(responseBody()).getJSONObject(0))));
    }

    @Then("the test history contains exactly these results in order")
    public void verifyHistory(DataTable expectedResults) throws Exception {
        List<Map<String, String>> expected = expectedResults.asMaps();
        JSONObject body = responseBody();
        JSONArray entries = historyEntries(body);
        assertEquals(expected.size(), body.getJSONObject("page").getInt("totalElements"));
        assertEquals(expected.size(), entries.length());

        for (int i = 0; i < expected.size(); i++) {
            JSONObject entry = entries.getJSONObject(i);
            Map<String, String> row = expected.get(i);
            assertEquals(row.get("test"), entry.getString("testTitle"));
            assertEquals(row.get("subject"), entry.getString("subjectName"));
            assertEquals(Instant.parse(row.get("submittedAt")), Instant.parse(entry.getString("submittedAt")));
            assertEquals(Boolean.valueOf(row.get("practice")), entry.get("practice"));
            assertEquals(Integer.parseInt(row.get("score")), entry.get("score"));
            assertEquals(Integer.parseInt(row.get("correct")), entry.get("correctCount"));
            assertEquals(Integer.parseInt(row.get("mistakes")), entry.get("incorrectCount"));
            assertEquals(Boolean.valueOf(row.get("withdrawn")), entry.get("withdrawn"));
            assertEquals(Boolean.valueOf(row.get("counts")), entry.get("countsForLeaderboard"));
            assertFalse(resultLink(entry).isBlank(), "Missing result link for " + row.get("test"));
        }
    }

    @Then("the first test history page contains only {string} out of {int} results")
    public void verifyFirstPage(String title, int total) throws Exception {
        JSONObject body = responseBody();
        JSONArray entries = historyEntries(body);
        assertEquals(total, body.getJSONObject("page").getInt("totalElements"));
        assertEquals(1, entries.length());
        assertEquals(title, entries.getJSONObject(0).getString("testTitle"));
    }

    @Then("the test history contains exactly these test titles in order")
    public void verifyHistoryTitles(DataTable expectedTitles) throws Exception {
        JSONObject body = responseBody();
        JSONArray entries = historyEntries(body);
        List<String> actual = new ArrayList<>();
        for (int i = 0; i < entries.length(); i++) {
            actual.add(entries.getJSONObject(i).getString("testTitle"));
        }

        List<String> expected = expectedTitles.asList();
        assertEquals(expected, actual);
        assertEquals(expected.size(), body.getJSONObject("page").getInt("totalElements"));
    }

    @Then("my test history has no results")
    public void verifyEmptyHistory() throws Exception {
        steps.result.andExpect(jsonPath("$.page.totalElements").value(0));
        JSONObject embedded = responseBody().optJSONObject("_embedded");
        if (embedded != null && embedded.has("testAttempts")) {
            assertEquals(0, embedded.getJSONArray("testAttempts").length());
        }
    }

    @After("@us-est-24 or @us-est-25 or @US-EST-37")
    public void deleteFixtures() {
        attempts.deleteAllById(attemptIds);
        tests.deleteAllById(testIds);
        subjects.deleteAllById(historySubjects.values().stream().map(Subject::getId).toList());
        if (student != null) {
            users.deleteById(student.getId());
        }
    }

    private void createStudent() {
        User user = new User();
        user.setUsername("history-" + UUID.randomUUID());
        user.setEmail(user.getUsername() + "@example.test");
        user.setPassword(PASSWORD);
        user.encodePassword();
        student = users.save(user);
    }

    private void createOfficialResult() {
        User admin = users.findByUsername("admin").orElseThrow();
        officialExam = publishedTest("Official exam", "Architecture", Test.TestType.OFFICIAL, admin);
        TestAttempt attempt = submittedAttempt(officialExam, student, OFFICIAL_SUBMISSION, 2, 1, 1);
        attempt.setUnansweredCount(1);
        attempt.setCountsForLeaderboard(true);
        attempt.setGradingSnapshotRecorded(true);
        attempt.getGradingQuestions().addAll(List.of(
                new AttemptQuestion(1L, 2, 1L),
                new AttemptQuestion(2L, 3, 3L),
                new AttemptQuestion(3L, 4, 5L)));
        saveAttempt(attempt);
    }

    private Test publishedTest(String title, String subjectName, Test.TestType type, User author) {
        Test test = new Test();
        test.setTitle(title);
        test.setSubject(historySubjects.computeIfAbsent(subjectName, this::createSubject));
        test.setAuthor(author);
        test.setTestType(type);
        test.setStatus(Test.Status.PUBLISHED);
        test.setIsPublic(true);
        test = tests.save(test);
        testIds.add(test.getId());
        return test;
    }

    private Subject createSubject(String name) {
        Subject subject = new Subject();
        subject.setName(name);
        return subjects.save(subject);
    }

    private TestAttempt submittedAttempt(Test test, User user, Instant submittedAt,
                                         int score, int correct, int incorrect) {
        TestAttempt attempt = new TestAttempt();
        attempt.setTest(test);
        attempt.setUser(user);
        attempt.setStatus(TestAttempt.Status.SUBMITTED);
        attempt.setStartedAt(submittedAt.minusSeconds(600));
        attempt.setSubmittedAt(submittedAt);
        attempt.setScore(score);
        attempt.setCorrectCount(correct);
        attempt.setIncorrectCount(incorrect);
        return attempt;
    }

    private void saveAttempt(TestAttempt attempt) {
        attemptIds.add(attempts.save(attempt).getId());
    }

    private void loginAsStudent() {
        authentication.iLoginAsWithPassword(student.getUsername(), PASSWORD);
    }

    private void request(MockHttpServletRequestBuilder request) throws Exception {
        steps.result = steps.mockMvc.perform(request.accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    private JSONObject responseBody() throws Exception {
        return new JSONObject(steps.result.andReturn().getResponse().getContentAsString());
    }

    private JSONArray historyEntries(JSONObject body) throws JSONException {
        return body.getJSONObject("_embedded").getJSONArray("testAttempts");
    }

    private String resultLink(JSONObject entry) throws JSONException {
        return entry.getJSONObject("_links").getJSONObject("self").getString("href");
    }
}
