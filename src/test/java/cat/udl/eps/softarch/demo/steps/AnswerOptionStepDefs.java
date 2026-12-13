package cat.udl.eps.softarch.demo.steps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.domain.Question;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.json.JSONObject;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

public class AnswerOptionStepDefs {
    private final StepDefs stepDefs;
    private final TestRepository testRepository;
    private final QuestionRepository questionRepository;
    private final AnswerOptionRepository answerOptionRepository;

    public AnswerOptionStepDefs(StepDefs stepDefs, TestRepository testRepository,
                                QuestionRepository questionRepository,
                                AnswerOptionRepository answerOptionRepository) {
        this.stepDefs = stepDefs;
        this.testRepository = testRepository;
        this.questionRepository = questionRepository;
        this.answerOptionRepository = answerOptionRepository;
    }

    @When("I add the option {string} to the question of test {string}")
    public void iAddTheOption(String text, String testTitle) throws Throwable {
        JSONObject option = new JSONObject()
                .put("question", findQuestion(testTitle).getUri())
                .put("optionText", text)
                .put("isCorrect", false);

        stepDefs.result = stepDefs.mockMvc.perform(
                post("/answerOptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(option.toString())
                        .characterEncoding(StandardCharsets.UTF_8)
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @When("I change the option {string} of test {string} to {string}")
    public void iChangeTheOption(String text, String testTitle, String newText) throws Throwable {
        JSONObject changes = new JSONObject().put("optionText", newText);

        stepDefs.result = stepDefs.mockMvc.perform(
                patch(findOption(testTitle, text).getUri())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(changes.toString())
                        .characterEncoding(StandardCharsets.UTF_8)
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @When("I remove the option {string} of test {string}")
    public void iRemoveTheOption(String text, String testTitle) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                delete(findOption(testTitle, text).getUri())
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    // Stored directly, bypassing the API limits, to prepare the scenario
    @Given("The question of test {string} has {int} options")
    public void theQuestionHasOptions(String testTitle, int total) {
        Question question = findQuestion(testTitle);
        int existing = answerOptionRepository.listByQuestionId(question.getId()).size();
        for (int i = existing; i < total; i++) {
            AnswerOption option = new AnswerOption();
            option.setQuestion(question);
            option.setOptionText("Option " + (i + 1));
            option.setIsCorrect(false);
            option.setOrderIndex(i);
            answerOptionRepository.save(option);
        }
    }

    @Then("The question of test {string} has the options {string} in this order")
    public void theQuestionHasTheOptionsInOrder(String testTitle, String expected) {
        List<String> actual = answerOptionRepository.listByQuestionId(findQuestion(testTitle).getId())
                .stream().map(AnswerOption::getOptionText).toList();
        assertEquals(Arrays.asList(expected.split(",\\s*")), actual);
    }

    // The tests in these scenarios have a single question
    private Question findQuestion(String testTitle) {
        Long testId = testRepository.findByTitle(testTitle).getFirst().getId();
        return questionRepository.listByTestId(testId).getFirst();
    }

    private AnswerOption findOption(String testTitle, String text) {
        return answerOptionRepository.listByQuestionId(findQuestion(testTitle).getId()).stream()
                .filter(o -> o.getOptionText().equals(text))
                .findFirst().orElseThrow();
    }
}
