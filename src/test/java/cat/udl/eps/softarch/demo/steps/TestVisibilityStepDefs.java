package cat.udl.eps.softarch.demo.steps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.When;
import org.json.JSONObject;
import org.springframework.http.MediaType;

public class TestVisibilityStepDefs {
    private final StepDefs stepDefs;
    private final TestRepository testRepository;
    private final TestAttemptRepository testAttemptRepository;

    public TestVisibilityStepDefs(StepDefs stepDefs, TestRepository testRepository,
                                  TestAttemptRepository testAttemptRepository) {
        this.stepDefs = stepDefs;
        this.testRepository = testRepository;
        this.testAttemptRepository = testAttemptRepository;
    }

    @When("I publish the test {string} without choosing a visibility")
    public void iPublishWithoutChoosingAVisibility(String title) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                patch(findTest(title).getUri())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("status", "PUBLISHED").toString())
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()));
    }

    @When("I set the visibility of the test {string} to {string}")
    public void iSetTheVisibility(String title, String visibility) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                patch(findTest(title).getUri())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("isPublic", "public".equals(visibility)).toString())
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()));
    }

    @When("I start an attempt on the test {string} through its link")
    public void iStartAnAttemptThroughTheLink(String title) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                post("/testAttempts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("test", findTest(title).getUri()).toString())
                        .with(AuthenticationStepDefs.authenticate()));
    }

    @And("The test {string} is discoverable by others")
    public void theTestIsDiscoverable(String title) throws Exception {
        assertListings(title, true);
    }

    @And("The test {string} is hidden from others")
    public void theTestIsHidden(String title) throws Exception {
        assertListings(title, false);
    }

    @And("The test {string} still has {int} stored attempt(s)")
    public void theTestStillHasAttempts(String title, int attempts) {
        assertEquals(attempts, testAttemptRepository.countByTest(findTest(title)));
    }

    // Catalog, search, subject page and public profile, as seen by another user
    private void assertListings(String title, boolean listed) throws Exception {
        Test test = findTest(title);
        for (String uri : new String[] {
                "/tests/search/catalog?size=1000",
                "/tests/search/findByTitleContaining?size=1000&text=" + title.replace(" ", "%20"),
                "/tests/search/findPublicPublishedBySubject?size=1000&subject=" + test.getSubject().getUri(),
                "/users/search/publicProfile?username=" + test.getAuthor().getUsername()}) {
            String body = stepDefs.mockMvc.perform(get(java.net.URI.create(uri))
                            .accept(MediaType.APPLICATION_JSON)
                            .with(httpBasic("linkholder", "password")))
                    .andReturn().getResponse().getContentAsString();
            assertEquals(listed, body.contains('"' + title + '"'), uri);
        }
    }

    private Test findTest(String title) {
        return testRepository.findByTitle(title).getFirst();
    }
}
