package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.*;
import cat.udl.eps.softarch.demo.repository.*;
import io.cucumber.java.en.*;
import org.json.*;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

public class TakeOfficialTestStepDefs {
    private final StepDefs steps;
    private final UserRepository users;
    private final SubjectRepository subjects;
    private final TestRepository tests;
    private final QuestionRepository questions;
    private final AnswerOptionRepository options;
    private Test test;
    private final List<Question> items = new ArrayList<>();
    private final List<List<AnswerOption>> choices = new ArrayList<>();
    private String student;
    private String attempt;
    private String answer;

    public TakeOfficialTestStepDefs(StepDefs steps, UserRepository users, SubjectRepository subjects,
                                    TestRepository tests, QuestionRepository questions, AnswerOptionRepository options) {
        this.steps = steps;
        this.users = users;
        this.subjects = subjects;
        this.tests = tests;
        this.questions = questions;
        this.options = options;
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
        test.setTestType(Test.TestType.OFFICIAL);
        test.setStatus(Test.Status.PUBLISHED);
        test.setIsPublic(true);
        test = tests.save(test);
        for (int i = 0; i < 2; i++) {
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
        MockHttpServletResponse response = request(post("/testAttempts"), new JSONObject().put("test", test.getUri()));
        assertEquals(201, response.getStatus(), response.getContentAsString());
        attempt = response.getHeader("Location");
        assertNotNull(attempt);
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

    @Then("the official result has score 2 with one correct and one incorrect answer")
    public void result() throws Exception {
        login(student);
        JSONObject json = new JSONObject(request(get(attempt), new JSONObject()).getContentAsString());
        assertEquals("SUBMITTED", json.getString("status"));
        assertEquals(2, json.getInt("score"));
        assertEquals(1, json.getInt("correctCount"));
        assertEquals(1, json.getInt("incorrectCount"));
        assertEquals(0, json.getInt("unansweredCount"));
    }

    private void status(String status) throws Exception {
        login("admin");
        MockHttpServletResponse response = request(patch(test.getUri()), new JSONObject().put("status", status));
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
}
