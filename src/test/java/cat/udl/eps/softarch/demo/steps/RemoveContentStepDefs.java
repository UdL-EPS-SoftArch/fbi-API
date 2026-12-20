package cat.udl.eps.softarch.demo.steps;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

import cat.udl.eps.softarch.demo.repository.TestRepository;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;

/** US-ADM-21: effects of a moderation withdrawal on other users. */
public class RemoveContentStepDefs {
    private final StepDefs stepDefs;
    private final TestRepository testRepository;

    public RemoveContentStepDefs(StepDefs stepDefs, TestRepository testRepository) {
        this.stepDefs = stepDefs;
        this.testRepository = testRepository;
    }

    @When("I open the test {string} by its link")
    public void iOpenTheTestByItsLink(String title) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                        get(testRepository.findByTitle(title).getFirst().getUri())
                                .accept(MediaType.APPLICATION_JSON)
                                .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @Then("my notifications include the resolution of my report about {string}")
    public void notificationsIncludeResolution(String title) throws Exception {
        String body = stepDefs.result.andReturn().getResponse().getContentAsString();
        assertTrue(body.contains("Your report about \\\"" + title + "\\\" was resolved"), body);
    }
}
