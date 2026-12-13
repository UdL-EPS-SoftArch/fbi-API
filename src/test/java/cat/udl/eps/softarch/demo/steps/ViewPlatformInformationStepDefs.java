package cat.udl.eps.softarch.demo.steps;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.json.JSONObject;
import org.springframework.http.MediaType;

/** US-COM-09: the Report a Problem page is public, but submitting a report requires an account. */
public class ViewPlatformInformationStepDefs {
    private final StepDefs stepDefs;

    public ViewPlatformInformationStepDefs(StepDefs stepDefs) {
        this.stepDefs = stepDefs;
    }

    @When("I report a platform problem with description {string}")
    public void iReportAPlatformProblem(String description) throws Exception {
        stepDefs.result = stepDefs.mockMvc.perform(
                        post("/reports")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(new JSONObject().put("reason", "BUG").put("description", description).toString())
                                .accept(MediaType.APPLICATION_JSON)
                                .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @Then("I am sent back to the page {string}")
    public void iAmSentBackToThePage(String path) throws Exception {
        stepDefs.result.andExpect(jsonPath("$.redirectTo", is(path)));
    }
}
