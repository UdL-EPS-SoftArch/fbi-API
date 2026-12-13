package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.domain.Question;
import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class SubjectLeaderboardParticipationStepDefs {
    private static final String PASSWORD = "password";

    private record PublishedTest(Test test, List<AnswerOption> correctOptions) {}
    private record Attempt(URI uri, User student) {}
    private record RankingRow(String username, int rank, int score) {}

    private final StepDefs steps;
    private final AuthenticationStepDefs authentication;
    private final UserRepository users;
    private final SubjectRepository subjects;
    private final TestRepository tests;
    private final QuestionRepository questions;
    private final AnswerOptionRepository options;
    private final TestAttemptRepository attempts;
    private final JdbcTemplate jdbc;
    private final LeaderboardService rankings;

    private final Map<String, User> students = new HashMap<>();
    private final Map<String, PublishedTest> publishedTests = new HashMap<>();
    private final Map<String, Attempt> submittedAttempts = new HashMap<>();
    private final Map<String, Attempt> pendingAttempts = new HashMap<>();
    private final List<Long> attemptIds = new ArrayList<>();
    private final List<Long> testIds = new ArrayList<>();
    private final List<Long> questionIds = new ArrayList<>();
    private final List<Long> optionIds = new ArrayList<>();
    private final Map<String, Subject> fixtureSubjects = new HashMap<>();

    public SubjectLeaderboardParticipationStepDefs(StepDefs steps, AuthenticationStepDefs authentication,
            UserRepository users, SubjectRepository subjects, TestRepository tests,
            QuestionRepository questions, AnswerOptionRepository options, TestAttemptRepository attempts,
            JdbcTemplate jdbc, LeaderboardService rankings) {
        this.steps = steps;
        this.authentication = authentication;
        this.users = users;
        this.subjects = subjects;
        this.tests = tests;
        this.questions = questions;
        this.options = options;
        this.attempts = attempts;
        this.jdbc = jdbc;
        this.rankings = rankings;
    }

    @Given("the following published tests for a subject leaderboard")
    public void publishedTests(DataTable table) {
        preparePublishedTests(table, List.of("student", "rival"));
    }

    @Given("the following published tests for the global leaderboard")
    public void globalPublishedTests(DataTable table) {
        preparePublishedTests(table, List.of("student", "rival", "custom-only"));
    }

    @Given("the following published official tests for a student")
    public void publishedOfficialTestsForStudent(DataTable table) {
        preparePublishedTests(table, List.of("student"));
    }

    private void preparePublishedTests(DataTable table, List<String> participants) {
        String suffix = UUID.randomUUID().toString();
        for (String name : participants) {
            User student = new User();
            student.setUsername(name + "-" + suffix);
            student.setEmail(student.getUsername() + "@example.test");
            student.setPassword(PASSWORD);
            student.encodePassword();
            students.put(name, users.save(student));
        }

        User administrator = users.findByUsername("admin").orElseThrow();
        for (Map<String, String> row : table.asMaps()) {
            String name = row.get("test");
            String subjectName = row.getOrDefault("subject", "Participation");
            Subject subject = fixtureSubjects.computeIfAbsent(subjectName, key -> {
                Subject fixture = new Subject();
                fixture.setName(key + " " + suffix);
                return subjects.save(fixture);
            });
            Test test = new Test();
            test.setTitle(name + " " + suffix);
            test.setSubject(subject);
            test.setTestType(Test.TestType.valueOf(row.get("type")));
            test.setAuthor(test.getTestType() == Test.TestType.OFFICIAL ? administrator : students.get("rival"));
            test.setStatus(Test.Status.PUBLISHED);
            test.setIsPublic(true);
            test = tests.save(test);
            testIds.add(test.getId());

            List<AnswerOption> correctOptions = new ArrayList<>();
            String[] scores = row.get("question scores").split(",");
            // Pad with unscored questions so the leaderboard fixtures can be republished.
            for (int index = 0; index < Math.max(scores.length, 5); index++) {
                Question question = new Question();
                question.setTest(test);
                question.setOrderIndex(index);
                question.setQuestionText("Question " + (index + 1));
                question.setScore(index < scores.length ? Integer.parseInt(scores[index].strip()) : 0);
                question = questions.save(question);
                questionIds.add(question.getId());
                correctOptions.add(saveOption(question, 0, "Correct", true));
                saveOption(question, 1, "Incorrect", false);
            }
            tests.updateMaxScore(test.getId(), questions.sumScoresByTestId(test.getId()).intValue());
            publishedTests.put(name, new PublishedTest(test, correctOptions));
        }
    }

    private AnswerOption saveOption(Question question, int index, String text, boolean correct) {
        AnswerOption option = new AnswerOption();
        option.setQuestion(question);
        option.setOrderIndex(index);
        option.setOptionText(text);
        option.setIsCorrect(correct);
        option = options.save(option);
        optionIds.add(option.getId());
        return option;
    }

    @When("{string} abandons an attempt on {string}")
    public void abandonAttempt(String student, String test) throws Exception {
        Attempt attempt = startAttempt(students.get(student), publishedTests.get(test).test());
        sendJson(patch(attempt.uri()), Map.of("status", "ABANDONED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ABANDONED"));
    }

    @When("{string} submits {string} with correct answers to questions {string} as {string}")
    public void submitAttempt(String student, String testName, String answeredQuestions, String alias) throws Exception {
        PublishedTest published = publishedTests.get(testName);
        List<AnswerOption> selectedOptions = new ArrayList<>();
        for (String number : answeredQuestions.split(",")) {
            selectedOptions.add(published.correctOptions().get(Integer.parseInt(number.strip()) - 1));
        }
        submitWithOptions(student, testName, selectedOptions, alias);
    }

    void submitWithOptions(String student, String testName, List<AnswerOption> selectedOptions, String alias)
            throws Exception {
        Attempt attempt = answerWithOptions(student, testName, selectedOptions);
        submit(attempt);
        submittedAttempts.put(alias, attempt);
    }

    // US-ADM-30: an attempt answered now and submitted later, for example after its test is withdrawn
    @Given("{string} answers questions {string} of {string} without submitting as {string}")
    public void answerWithoutSubmitting(String student, String answeredQuestions, String testName, String alias)
            throws Exception {
        PublishedTest published = publishedTests.get(testName);
        List<AnswerOption> selectedOptions = new ArrayList<>();
        for (String number : answeredQuestions.split(",")) {
            selectedOptions.add(published.correctOptions().get(Integer.parseInt(number.strip()) - 1));
        }
        pendingAttempts.put(alias, answerWithOptions(student, testName, selectedOptions));
    }

    @When("{string} submits the pending attempt {string}")
    public void submitPendingAttempt(String student, String alias) throws Exception {
        Attempt attempt = pendingAttempts.remove(alias);
        assertEquals(students.get(student).getId(), attempt.student().getId(), "The attempt belongs to " + student);
        authentication.iLoginAsWithPassword(attempt.student().getUsername(), PASSWORD);
        submit(attempt);
        submittedAttempts.put(alias, attempt);
    }

    private Attempt answerWithOptions(String student, String testName, List<AnswerOption> selectedOptions)
            throws Exception {
        User participant = student.equals("admin") ? users.findByUsername("admin").orElseThrow() : students.get(student);
        PublishedTest published = publishedTests.get(testName);
        Attempt attempt = startAttempt(participant, published.test());
        for (AnswerOption option : selectedOptions) {
            sendJson(post("/answerAttempts"), Map.of(
                    "attempt", attempt.uri().toString(),
                    "question", option.getQuestion().getUri(),
                    "selectedOption", option.getUri()))
                    .andExpect(status().isCreated());
        }
        return attempt;
    }

    private void submit(Attempt attempt) throws Exception {
        sendJson(patch(attempt.uri()), Map.of("status", "SUBMITTED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));
    }

    URI startParticipationAttempt(String student, String test) throws Exception {
        return startAttempt(students.get(student), fixtureTest(test)).uri();
    }

    URI submittedAttemptUri(String alias) {
        return submittedAttempts.get(alias).uri();
    }

    ResultActions asAttemptOwner(String alias, MockHttpServletRequestBuilder request) throws Exception {
        return steps.mockMvc.perform(request.accept(MediaType.APPLICATION_JSON)
                .with(httpBasic(submittedAttempts.get(alias).student().getUsername(), PASSWORD)));
    }

    private Attempt startAttempt(User student, Test test) throws Exception {
        authentication.iLoginAsWithPassword(student.getUsername(), PASSWORD);
        String location = sendJson(post("/testAttempts"), Map.of("test", test.getUri()))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader("Location");
        assertNotNull(location, "The attempt response must include its Location");
        URI uri = URI.create(location);
        String path = uri.getPath();
        attemptIds.add(Long.parseLong(path.substring(path.lastIndexOf('/') + 1)));
        return new Attempt(uri, student);
    }

    @Then("the participation attempt {string} is submitted with score {int}")
    public void assertAttempt(String alias, int score) throws Exception {
        authentication.iLoginAsWithPassword(submittedAttempts.get(alias).student().getUsername(), PASSWORD);
        submittedAttempt(alias).andExpect(jsonPath("$.score").value(score));
    }

    ResultActions submittedAttempt(String alias) throws Exception {
        Attempt attempt = submittedAttempts.get(alias);
        return steps.mockMvc.perform(get(attempt.uri()).accept(MediaType.APPLICATION_JSON)
                        .with(httpBasic(attempt.student().getUsername(), PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));
    }

    @When("the administrator changes participation test {string} to {string}")
    public void changeTestStatus(String name, String status) throws Exception {
        authentication.iLoginAsWithPassword("admin", PASSWORD);
        var update = patch(publishedTests.get(name).test().getUri());
        if ("WITHDRAWN".equals(status)) {
            update.queryParam("confirmed", "true");
        }
        steps.result = sendJson(update, Map.of("status", status))
                .andExpect(jsonPath("$.status").value(status));
    }

    @Then("the participation leaderboard contains")
    public void assertLeaderboard(DataTable table) throws Exception {
        authentication.iMNotLoggedIn();
        Subject subject = fixtureSubjects.get("Participation");
        JsonNode subjectResource = body(request(get(subject.getUri())).andExpect(status().isOk()));
        String href = subjectResource.path("_links").path("leaderboard").path("href").asString();
        JsonNode leaderboard = body(request(get(URI.create(href))
                .param("projection", "leaderboardSummary")).andExpect(status().isOk()));

        List<RankingRow> expected = table.asMaps().stream().map(row -> new RankingRow(
                students.get(row.get("student")).getUsername(),
                Integer.parseInt(row.get("rank")), Integer.parseInt(row.get("score")))).toList();
        List<RankingRow> actual = new ArrayList<>();
        for (JsonNode entry : leaderboard.path("_embedded").path("leaderboards")) {
            actual.add(new RankingRow(entry.path("username").asString(),
                    entry.path("rank").asInt(), entry.path("score").asInt()));
        }
        assertEquals(expected, actual, "Subject leaderboard rows in rank order");
        assertEquals(expected.size(), leaderboard.path("page").path("totalElements").asInt(-1));
    }

    private ResultActions sendJson(MockHttpServletRequestBuilder request, Map<String, String> payload) throws Exception {
        return request(request.contentType(MediaType.APPLICATION_JSON)
                .content(steps.mapper.writeValueAsString(payload)));
    }

    private ResultActions request(MockHttpServletRequestBuilder request) throws Exception {
        return steps.mockMvc.perform(request.accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return steps.mapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    String fixtureUsername(String alias) {
        return students.get(alias).getUsername();
    }

    Subject fixtureSubject(String name) {
        return fixtureSubjects.get(name);
    }

    Test fixtureTest(String name) {
        return publishedTests.get(name).test();
    }

    Question fixtureQuestion(String test, int number) {
        return publishedTests.get(test).correctOptions().get(number - 1).getQuestion();
    }

    @After("@US-EST-05 or @US-EST-06 or @US-EST-26 or @US-EST-49 or @US-ADM-10 or @US-ADM-17 or @US-ADM-18 or @US-ADM-27 or @US-ADM-30 or @US-ADM-31")
    public void cleanup() {
        for (Long attemptId : attemptIds) {
            jdbc.update("DELETE FROM answer_attempt WHERE attempt_id = ?", attemptId);
        }
        attempts.deleteAllById(attemptIds);
        options.deleteAllById(optionIds);
        questions.deleteAllById(questionIds);
        tests.deleteAllById(testIds);
        for (User student : students.values()) {
            jdbc.update("DELETE FROM notification WHERE recipient_id = ?", student.getId());
            jdbc.update("DELETE FROM user_badge WHERE user_id = ?", student.getId());
            jdbc.update("DELETE FROM leaderboard WHERE user_id = ?", student.getId());
        }
        users.deleteAll(students.values());
        subjects.deleteAllById(fixtureSubjects.values().stream().map(Subject::getId).toList());
        if (!attemptIds.isEmpty()) {
            rankings.recalculateAll();
        }
    }
}
