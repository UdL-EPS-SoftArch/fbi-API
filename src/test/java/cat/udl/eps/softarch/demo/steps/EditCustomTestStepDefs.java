package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.repository.TestRepository;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

public class EditCustomTestStepDefs {
    private final StepDefs steps;
    private final TestRepository tests;

    public EditCustomTestStepDefs(StepDefs steps, TestRepository tests) {
        this.steps = steps;
        this.tests = tests;
    }

    @When("I open the custom editor information for {string}")
    public void openEditorInformation(String title) throws Exception {
        steps.result = steps.mockMvc.perform(get(testUri(title) + "/customTestEdit")
                .with(AuthenticationStepDefs.authenticate()));
    }

    @When("I patch the details of {string} with:")
    public void patchDetails(String title, String changes) throws Exception {
        steps.result = steps.mockMvc.perform(patch(testUri(title))
                .contentType(MediaType.APPLICATION_JSON)
                .content(changes)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @Then("the custom editor reports {int} submitted attempts")
    public void editorReportsAttemptCount(int count) throws Exception {
        steps.result.andExpect(jsonPath("$.submittedAttemptCount").value(count));
    }

    @Then("the edit reports publication validation errors")
    public void editorReportsPublicationErrors() throws Exception {
        steps.result.andExpect(jsonPath("$.code").value("PUBLICATION_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.publishable").value(false));
    }

    private String testUri(String title) {
        return tests.findByTitle(title).getFirst().getUri();
    }
}
