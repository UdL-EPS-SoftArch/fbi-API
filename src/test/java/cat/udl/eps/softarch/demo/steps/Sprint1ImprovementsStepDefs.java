package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.domain.Question;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
import cat.udl.eps.softarch.demo.repository.SubjectRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/** Regression checks for the improvements requested in the Sprint 1 review (#214). */
public class Sprint1ImprovementsStepDefs {
    private static final String SUBJECT = "Sprint Fixes";

    private final StepDefs steps;
    private final SubjectRepository subjects;
    private final TestRepository tests;
    private final QuestionRepository questions;
    private final AnswerOptionRepository options;
    private final JdbcTemplate jdbc;

    private final Map<String, Test> fixtures = new HashMap<>();
    private final Map<String, Question> firstQuestions = new HashMap<>();

    public Sprint1ImprovementsStepDefs(StepDefs steps, SubjectRepository subjects, TestRepository tests,
                                       QuestionRepository questions, AnswerOptionRepository options,
                                       JdbcTemplate jdbc) {
        this.steps = steps;
        this.subjects = subjects;
        this.tests = tests;
        this.questions = questions;
        this.options = options;
        this.jdbc = jdbc;
    }

    @Given("there is a published public official test {string} without author with {int} question of {int} options")
    public void authorlessOfficialTest(String title, int questionCount, int optionCount) {
        Test test = new Test();
        test.setTitle(title);
        test.setSubject(subjects.findByName(SUBJECT).getFirst());
        test.setTestType(Test.TestType.OFFICIAL);
        test.setStatus(Test.Status.PUBLISHED);
        test.setIsPublic(true);
        test.setPublishedAt(Instant.now());
        test.setMaxScore(questionCount);
        test = tests.save(test);
        fixtures.put(title, test);
        for (int i = 0; i < questionCount; i++) {
            Question question = new Question();
            question.setTest(test);
            question.setQuestionText("Question " + (i + 1) + " of " + title);
            question.setOrderIndex(i);
            question.setScore(1);
            question = questions.save(question);
            firstQuestions.putIfAbsent(title, question);
            for (int j = 0; j < optionCount; j++) {
                AnswerOption option = new AnswerOption();
                option.setQuestion(question);
                option.setOptionText("Option " + (j + 1));
                option.setIsCorrect(j == 0);
                option.setOrderIndex(j);
                options.save(option);
            }
        }
    }

    @When("I list the questions of the test {string}")
    public void listQuestions(String title) throws Exception {
        steps.result = steps.mockMvc.perform(get("/questions/search/findByTest")
                .param("test", fixtures.get(title).getUri())
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @When("I list the options of the first question of the test {string}")
    public void listOptions(String title) throws Exception {
        steps.result = steps.mockMvc.perform(get("/answerOptions/search/findByQuestion")
                .param("question", firstQuestions.get(title).getUri())
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @When("I check through the API whether the username {string} exists")
    public void checkUsername(String username) throws Exception {
        steps.result = steps.mockMvc.perform(get("/users/search/existsByUsername")
                .param("username", username)
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @Then("the listed questions are {int}")
    public void listedQuestions(int count) throws Exception {
        steps.result.andExpect(jsonPath("$._embedded.questions.length()").value(count));
    }

    @Then("the listed options are {int}")
    public void listedOptions(int count) throws Exception {
        steps.result.andExpect(jsonPath("$._embedded.answerOptions.length()").value(count));
    }

    @After("@sprint1-fixes")
    public void cleanup() {
        for (Test test : fixtures.values()) {
            jdbc.update("DELETE FROM answer_option WHERE question_id IN (SELECT id FROM question WHERE test_id = ?)",
                    test.getId());
            jdbc.update("DELETE FROM question WHERE test_id = ?", test.getId());
            jdbc.update("DELETE FROM test WHERE id = ?", test.getId());
        }
    }
}
