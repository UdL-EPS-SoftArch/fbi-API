package cat.udl.eps.softarch.demo.steps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.domain.Question;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
import cat.udl.eps.softarch.demo.repository.SubjectRepository;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

public class DeleteCustomTestStepDefs {
    private static final String SUBJECT = "Deletion Chemistry";

    private final StepDefs stepDefs;
    private final UserRepository userRepository;
    private final SubjectRepository subjectRepository;
    private final TestRepository testRepository;
    private final QuestionRepository questionRepository;
    private final AnswerOptionRepository answerOptionRepository;
    private final TestAttemptRepository testAttemptRepository;
    private final JdbcTemplate jdbc;

    // Ids by title, remembered when the test is created: they are still needed once it is deleted
    private final Map<String, Long> testIds = new HashMap<>();

    public DeleteCustomTestStepDefs(StepDefs stepDefs, UserRepository userRepository,
                                    SubjectRepository subjectRepository, TestRepository testRepository,
                                    QuestionRepository questionRepository,
                                    AnswerOptionRepository answerOptionRepository,
                                    TestAttemptRepository testAttemptRepository, JdbcTemplate jdbc) {
        this.stepDefs = stepDefs;
        this.userRepository = userRepository;
        this.subjectRepository = subjectRepository;
        this.testRepository = testRepository;
        this.questionRepository = questionRepository;
        this.answerOptionRepository = answerOptionRepository;
        this.testAttemptRepository = testAttemptRepository;
        this.jdbc = jdbc;
    }

    // Stored directly: publishing is not under test here, only what deletion has to remove
    @Given("{string} has a published custom test {string} with {int} questions")
    public void hasAPublishedCustomTest(String username, String title, int questions) {
        Test test = new Test();
        test.setTitle(title);
        test.setSubject(subjectRepository.findByName(SUBJECT).getFirst());
        test.setAuthor(userRepository.findByUsername(username).orElseThrow());
        test.setTestType(Test.TestType.CUSTOM);
        test.setStatus(Test.Status.PUBLISHED);
        test.setIsPublic(true);
        test.setPublishedAt(Instant.now());
        test.setMaxScore(questions);
        test = testRepository.save(test);
        testIds.put(title, test.getId());

        for (int i = 0; i < questions; i++) {
            Question question = new Question();
            question.setTest(test);
            question.setQuestionText("Question " + (i + 1) + " of " + title);
            question.setOrderIndex(i);
            question.setScore(1);
            question = questionRepository.save(question);
            for (int j = 0; j < 2; j++) {
                AnswerOption option = new AnswerOption();
                option.setQuestion(question);
                option.setOptionText("Option " + (j + 1));
                option.setIsCorrect(j == 0);
                option.setOrderIndex(j);
                answerOptionRepository.save(option);
            }
        }
    }

    // Through the API, as the author, so the real preview flow runs (it must not leave an attempt)
    @And("{string} has previewed the test {string}")
    public void hasPreviewedTheTest(String username, String title) throws Throwable {
        AuthenticationStepDefs.currentUsername = username;
        AuthenticationStepDefs.currentPassword = "password";
        JSONObject preview = new JSONObject()
                .put("test", "/tests/" + testId(title))
                .put("answers", new JSONArray());
        stepDefs.mockMvc.perform(
                        post("/test-previews")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(preview.toString())
                                .characterEncoding(StandardCharsets.UTF_8)
                                .accept(MediaType.APPLICATION_JSON)
                                .with(AuthenticationStepDefs.authenticate()))
                .andDo(print())
                .andExpect(status().isCreated());
        assertEquals(0, attemptCount(title));
    }

    @And("{string} has an attempt with status {string} on test {string}")
    public void hasAnAttemptWithStatus(String username, String attemptStatus, String title) {
        TestAttempt attempt = new TestAttempt();
        attempt.setUser(userRepository.findByUsername(username).orElseThrow());
        attempt.setTest(testRepository.findByTitle(title).getFirst());
        attempt.setStatus(TestAttempt.Status.valueOf(attemptStatus));
        attempt.setStartedAt(Instant.now());
        if (attempt.getStatus() == TestAttempt.Status.SUBMITTED) {
            attempt.setSubmittedAt(Instant.now());
        }
        testAttemptRepository.save(attempt);
    }

    @When("I delete the test {string}")
    public void iDeleteTheTest(String title) throws Throwable {
        // Without an Accept header Spring Data REST answers 204 No Content (with it, 200 and the deleted body)
        stepDefs.result = stepDefs.mockMvc.perform(
                        delete("/tests/{id}", testId(title))
                                .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @When("I make the test {string} private")
    public void iMakeTheTestPrivate(String title) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                        patch("/tests/{id}", testId(title))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(new JSONObject().put("isPublic", false).toString())
                                .characterEncoding(StandardCharsets.UTF_8)
                                .accept(MediaType.APPLICATION_JSON)
                                .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    // Checked in the database, not through the API, so visibility rules cannot hide the answer
    @Then("The test {string} no longer exists")
    public void theTestNoLongerExists(String title) {
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM test WHERE id = ?", Long.class, testId(title)));
    }

    @And("The test {string} has no questions left")
    public void theTestHasNoQuestionsLeft(String title) {
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM question WHERE test_id = ?", Long.class,
                testId(title)));
    }

    @And("The test {string} still exists with {int} attempt\\(s)")
    public void theTestStillExistsWithAttempts(String title, int attempts) {
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM test WHERE id = ?", Long.class, testId(title)));
        assertEquals(attempts, attemptCount(title));
    }

    @And("The test {string} is private")
    public void theTestIsPrivate(String title) {
        assertFalse(jdbc.queryForObject("SELECT is_public FROM test WHERE id = ?", Boolean.class, testId(title)));
    }

    private long attemptCount(String title) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM test_attempt WHERE test_id = ?", Long.class, testId(title));
    }

    private Long testId(String title) {
        Long id = testIds.get(title);
        if (id == null) {
            throw new IllegalStateException("Unknown test " + title);
        }
        return id;
    }
}
