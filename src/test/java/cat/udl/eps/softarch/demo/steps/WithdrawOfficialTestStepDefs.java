package cat.udl.eps.softarch.demo.steps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

import cat.udl.eps.softarch.demo.repository.TestRepository;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.json.JSONObject;
import org.springframework.http.MediaType;

public class WithdrawOfficialTestStepDefs {
    private final StepDefs stepDefs;
    private final TestRepository testRepository;

    public WithdrawOfficialTestStepDefs(StepDefs stepDefs, TestRepository testRepository) {
        this.stepDefs = stepDefs;
        this.testRepository = testRepository;
    }

    @When("I set the status of the test {string} to {string} with confirmation {string}")
    public void iSetTheStatus(String title, String status, String confirmed) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                        patch(testRepository.findByTitle(title).getFirst().getUri())
                                .queryParam("confirmed", confirmed)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(new JSONObject().put("status", status).toString())
                                .accept(MediaType.APPLICATION_JSON)
                                .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @Then("The catalog lists {string}")
    public void theCatalogLists(String title) throws Throwable {
        assertEquals(true, catalog().contains('"' + title + '"'));
    }

    @Then("The catalog does not list {string}")
    public void theCatalogDoesNotList(String title) throws Throwable {
        assertEquals(false, catalog().contains('"' + title + '"'));
    }

    private String catalog() throws Throwable {
        return stepDefs.mockMvc.perform(get("/tests/search/catalog?size=1000")
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andReturn().getResponse().getContentAsString();
    }
}
