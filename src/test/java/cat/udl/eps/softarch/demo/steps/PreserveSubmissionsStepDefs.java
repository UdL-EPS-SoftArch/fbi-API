package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-ADM-31: edits to a test with submitted attempts create a new version, official or custom. */
public class PreserveSubmissionsStepDefs {
    private static final String PASSWORD = "password";

    private final StepDefs steps;
    private final SubjectLeaderboardParticipationStepDefs participation;
    private final AuthenticationStepDefs authentication;
    private final AnswerOptionRepository options;

    private String testUri;
    private JsonNode originalVersion;
    private ResultActions editResponse;

    public PreserveSubmissionsStepDefs(StepDefs steps, SubjectLeaderboardParticipationStepDefs participation,
                                       AuthenticationStepDefs authentication, AnswerOptionRepository options) {
        this.steps = steps;
        this.participation = participation;
        this.authentication = authentication;
        this.options = options;
    }

    @Given("I login as the author of {string} and remember its version")
    public void loginAsAuthor(String name) throws Exception {
        Test test = participation.fixtureTest(name);
        testUri = test.getUri();
        authentication.iLoginAsWithPassword(test.getAuthor().getUsername(), PASSWORD);
        originalVersion = requireVersion(body(readTest()).path("version"));
    }

    @When("I change the first question of {string} to {string} worth {int} points")
    public void changeFirstQuestion(String test, String text, int score) throws Exception {
        edit(participation.fixtureQuestion(test, 1).getUri(), Map.of("questionText", text, "score", score));
    }

    @When("I mark option {int} of the first question of {string} as correct")
    public void changeCorrectAnswer(int option, String test) throws Exception {
        Long questionId = participation.fixtureQuestion(test, 1).getId();
        AnswerOption chosen = options.listByQuestionId(questionId).get(option - 1);
        edit(chosen.getUri(), Map.of("isCorrect", true));
    }

    @Then("the edit saved a new version of {string} with a submitted attempt count of {int} in the warning")
    public void verifyVersionedEdit(String test, int attemptCount) throws Exception {
        JsonNode reportedVersion = body(editResponse).path("officialEdit").path("version");
        JsonNode currentVersion = body(readTest()).path("version");
        assertAll(
                () -> editResponse.andExpect(jsonPath("$.officialEdit.attemptCount").value(attemptCount)),
                () -> assertEquals(requireVersion(reportedVersion), currentVersion, "Saved version is now current"),
                () -> assertNotEquals(originalVersion, currentVersion, "The edit creates a new version"));
    }

    @Then("the edit response does not offer the leaderboard correction flow")
    public void verifyNoCorrectionOffer() throws Exception {
        editResponse.andExpect(jsonPath("$._links.leaderboardCorrection").doesNotExist());
    }

    @Then("{string} keeps its version and the edit gives no attempt warning")
    public void verifySameVersion(String test) throws Exception {
        editResponse.andExpect(jsonPath("$.officialEdit").doesNotExist());
        assertEquals(originalVersion, body(readTest()).path("version"), "Version after an edit without submissions");
    }

    @Then("the attempt {string} shows question {string}, correct answer {string} and score {int}")
    public void verifyAttemptReview(String alias, String question, String answer, int score) throws Exception {
        review(alias)
                .andExpect(jsonPath("$.score").value(score))
                .andExpect(jsonPath("$.questions[0].questionText").value(question))
                .andExpect(jsonPath("$.questions[0].selectedOption.text").value(answer))
                .andExpect(jsonPath("$.questions[0].correctOption.text").value(answer))
                .andExpect(jsonPath("$.questions[0].awardedScore").value(score));
    }

    @Then("the attempt {string} review identifies the version from before the edit")
    public void verifyOriginalAttemptVersion(String alias) throws Exception {
        assertEquals(originalVersion, body(review(alias)).path("testVersion"));
    }

    @Then("the attempt {string} review identifies the version returned by the edit")
    public void verifyNewAttemptVersion(String alias) throws Exception {
        assertEquals(requireVersion(body(editResponse).at("/officialEdit/version")),
                body(review(alias)).path("testVersion"));
    }

    private void edit(String uri, Map<String, ?> changes) throws Exception {
        editResponse = request(patch(uri).contentType(MediaType.APPLICATION_JSON)
                .content(steps.mapper.writeValueAsString(changes)));
        steps.result = editResponse;
    }

    private ResultActions readTest() throws Exception {
        return request(get(testUri)).andExpect(status().isOk());
    }

    // The attempt owner reads the review, whoever made the last edit
    private ResultActions review(String alias) throws Exception {
        String path = participation.submittedAttemptUri(alias).getPath() + "/review";
        return participation.asAttemptOwner(alias, get(path)).andExpect(status().isOk());
    }

    private ResultActions request(MockHttpServletRequestBuilder request) throws Exception {
        return steps.mockMvc.perform(request.accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return steps.mapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private JsonNode requireVersion(JsonNode version) {
        assertFalse(version.isMissingNode() || version.isNull(), "The response identifies the test version");
        return version;
    }
}
