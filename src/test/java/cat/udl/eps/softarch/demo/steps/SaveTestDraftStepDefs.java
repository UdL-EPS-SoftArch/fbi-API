package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.repository.QuestionRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;

import java.net.URI;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

public class SaveTestDraftStepDefs {
    private final StepDefs steps;
    private final TestRepository tests;
    private final QuestionRepository questions;

    public SaveTestDraftStepDefs(StepDefs steps, TestRepository tests, QuestionRepository questions) {
        this.steps = steps;
        this.tests = tests;
        this.questions = questions;
    }

    @When("I reopen the draft from My tests")
    public void reopenDraft() throws Exception {
        var link = steps.mapper.readTree(steps.result.andReturn().getResponse().getContentAsString())
                .at("/_embedded/tests/0/_links/self/href").asString();
        assertFalse(link.isBlank(), "My tests should link to the saved draft");
        steps.result = steps.mockMvc.perform(get(URI.create(link))
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @Then("The reopened test is a private draft with description {string}")
    public void reopenedDraftContainsChanges(String description) throws Exception {
        steps.result.andExpect(jsonPath("$.description").value(description))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.isPublic").value(false));
    }

    @When("I open the question of draft {string}")
    public void openQuestion(String title) throws Exception {
        Long testId = tests.findByTitle(title).getFirst().getId();
        String questionUri = questions.listByTestId(testId).getFirst().getUri();
        steps.result = steps.mockMvc.perform(get(questionUri)
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @Then("The question reads {string} and is worth {int} points")
    public void questionContainsSavedTextAndScore(String questionText, int score) throws Exception {
        steps.result.andExpect(jsonPath("$.questionText").value(questionText))
                .andExpect(jsonPath("$.score").value(score));
    }

    @Then("The retrieved draft option reads {string} and has no correct mark")
    public void optionContainsSavedTextAndIsIncorrect(String optionText) throws Exception {
        steps.result.andExpect(jsonPath("$.optionText").value(optionText))
                .andExpect(jsonPath("$.isCorrect").value(false));
    }
}
