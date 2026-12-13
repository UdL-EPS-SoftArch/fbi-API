package cat.udl.eps.softarch.demo.steps;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;

public class DeleteTestStepDefs {
    private final StepDefs stepDefs;
    private final TestRepository testRepository;
    private final TestAttemptRepository testAttemptRepository;
    private final UserRepository userRepository;

    public DeleteTestStepDefs(StepDefs stepDefs, TestRepository testRepository,
                              TestAttemptRepository testAttemptRepository, UserRepository userRepository) {
        this.stepDefs = stepDefs;
        this.testRepository = testRepository;
        this.testAttemptRepository = testAttemptRepository;
        this.userRepository = userRepository;
    }

    @And("The test {string} is publicly published")
    public void theTestIsPubliclyPublished(String title) {
        Test test = findTest(title);
        test.setStatus(Test.Status.PUBLISHED);
        test.setIsPublic(true);
        testRepository.save(test);
    }

    @And("Someone has an unfinished attempt on the test {string}")
    public void someoneHasAnUnfinishedAttempt(String title) {
        TestAttempt attempt = new TestAttempt();
        attempt.setTest(findTest(title));
        attempt.setUser(userRepository.findByUsername("stranger").orElseThrow());
        attempt.setAttemptType(TestAttempt.AttemptType.REGULAR);
        attempt.setStatus(TestAttempt.Status.IN_PROGRESS);
        testAttemptRepository.save(attempt);
    }

    @When("I delete the test {string}")
    public void iDeleteTheTest(String title) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                delete(findTest(title).getUri())
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @And("The test {string} is not listed in {string}")
    public void theTestIsNotListedIn(String title, String search) throws Throwable {
        search(search).andExpect(jsonPath("$._embedded.tests[?(@.title == '" + title + "')]").isEmpty());
    }

    @And("The test {string} is listed in {string}")
    public void theTestIsListedIn(String title, String search) throws Throwable {
        search(search).andExpect(jsonPath("$._embedded.tests[?(@.title == '" + title + "')]").isNotEmpty());
    }

    private org.springframework.test.web.servlet.ResultActions search(String search) throws Exception {
        return stepDefs.mockMvc.perform(
                get("/tests/search/" + search)
                        .param("size", "1000")
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andExpect(status().isOk());
    }

    private Test findTest(String title) {
        return testRepository.findByTitle(title).getFirst();
    }
}
