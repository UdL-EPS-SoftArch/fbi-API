package cat.udl.eps.softarch.demo.steps;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

import cat.udl.eps.softarch.demo.repository.TestRepository;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;

public class OfficialTestPublicationStepDefs {
    private final StepDefs stepDefs;
    private final TestRepository testRepository;

    public OfficialTestPublicationStepDefs(StepDefs stepDefs, TestRepository testRepository) {
        this.stepDefs = stepDefs;
        this.testRepository = testRepository;
    }

    @When("I publish the unvalidated test {string} confirming the warning")
    public void iPublishConfirming(String title) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                        patch(testRepository.findByTitle(title).getFirst().getUri())
                                .queryParam("confirmed", "true")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\": \"PUBLISHED\", \"isPublic\": true}")
                                .accept(MediaType.APPLICATION_JSON)
                                .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }
}
