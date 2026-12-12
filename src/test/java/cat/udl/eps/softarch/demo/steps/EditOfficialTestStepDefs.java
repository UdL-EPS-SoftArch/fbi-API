package cat.udl.eps.softarch.demo.steps;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

public class EditOfficialTestStepDefs {
    private final StepDefs steps;
    private final SubjectLeaderboardParticipationStepDefs participation;
    private final AdministrativeAuditLogStepDefs auditLog;
    private final UserRepository users;
    private final AnswerOptionRepository options;
    private final JdbcTemplate jdbc;

    private User administrator;
    private String testUri;
    private JsonNode originalVersion;
    private ResultActions editResponse;

    public EditOfficialTestStepDefs(StepDefs steps, SubjectLeaderboardParticipationStepDefs participation,
                                    AdministrativeAuditLogStepDefs auditLog, UserRepository users,
                                    AnswerOptionRepository options, JdbcTemplate jdbc) {
        this.steps = steps;
        this.participation = participation;
        this.auditLog = auditLog;
        this.users = users;
        this.options = options;
        this.jdbc = jdbc;
    }

    @Given("there is a second administrator named {string}")
    public void registerAdministrator(String username) {
        User user = new User();
        user.setUsername(username);
        user.setEmail(username + "@example.test");
        user.setPassword("password");
        user.setRole(User.Role.ADMIN);
        user.encodePassword();
        administrator = users.save(user);
    }

    @Given("{string} has an in-progress attempt on official test {string}")
    public void startAttempt(String student, String test) throws Exception {
        participation.startParticipationAttempt(student, test);
    }

    @Given("official attempt {string} predates version identifiers and review text snapshots")
    public void simulateOlderAttempt(String alias) {
        String path = participation.submittedAttemptUri(alias).getPath();
        long id = Long.parseLong(path.substring(path.lastIndexOf('/') + 1));
        jdbc.update("UPDATE test_attempt SET test_version = NULL WHERE id = ?", id);
        jdbc.update("UPDATE attempt_question_snapshot SET question_text = NULL WHERE attempt_id = ?", id);
        jdbc.update("DELETE FROM attempt_option_snapshot WHERE attempt_id = ?", id);
    }

    @Given("I remember the current version and audit target of official test {string}")
    public void rememberVersionAndAuditTarget(String name) throws Exception {
        Test test = participation.fixtureTest(name);
        testUri = test.getUri();
        auditLog.selectTest(test.getTitle());
        originalVersion = body(readTest()).path("version");
    }

    @When("I change the description of official test {string} to {string}")
    public void changeDescription(String test, String description) throws Exception {
        testUri = participation.fixtureTest(test).getUri();
        edit(testUri, Map.of("description", description));
    }

    @When("I change the first question of official test {string} to {string} worth {int} points")
    public void changeFirstQuestion(String test, String text, int score) throws Exception {
        edit(participation.fixtureQuestion(test, 1).getUri(), Map.of("questionText", text, "score", score));
    }

    @When("I mark option {int} of the first question of official test {string} as correct")
    public void changeCorrectAnswer(int option, String test) throws Exception {
        edit(option(test, option).getUri(), Map.of("isCorrect", true));
    }

    @When("{string} submits official test {string} selecting option {int} of the first question as {string}")
    public void submitWithOption(String student, String test, int option, String alias) throws Exception {
        participation.submitWithOptions(student, test, List.of(option(test, option)), alias);
    }

    @Then("the official test has description {string} on the same version without an attempt warning")
    public void verifyDirectEdit(String description) throws Exception {
        JsonNode current = body(readTest().andExpect(jsonPath("$.description").value(description)));
        editResponse.andExpect(jsonPath("$.officialEdit.attemptCount").doesNotExist());
        assertEquals(requireVersion(originalVersion), current.path("version"), "Official test version after direct edit");
    }

    @Then("the edit saved a new official test version with a submitted attempt count of {int} in the warning")
    public void verifyVersionedEdit(int attemptCount) throws Exception {
        JsonNode reportedVersion = body(editResponse).path("officialEdit").path("version");
        JsonNode currentVersion = body(readTest()).path("version");
        assertAll(
                () -> editResponse.andExpect(jsonPath("$.officialEdit.attemptCount").value(attemptCount)),
                () -> assertEquals(requireVersion(reportedVersion), currentVersion, "Saved version is now current"),
                () -> assertNotEquals(requireVersion(originalVersion), currentVersion, "The edit creates a new version"));
    }

    @Then("the official edit response offers the leaderboard correction flow")
    public void verifyCorrectionOffer() throws Exception {
        editResponse.andExpect(jsonPath("$._links.leaderboardCorrection.href").isString());
        String link = body(editResponse).at("/_links/leaderboardCorrection/href").asString();
        assertEquals("/leaderboard-corrections", URI.create(link).getPath());
    }

    @Then("the official attempt {string} shows question {string}, correct answer {string} and score {int}")
    public void verifyAttemptReview(String alias, String question, String answer, int score) throws Exception {
        review(alias)
                .andExpect(jsonPath("$.score").value(score))
                .andExpect(jsonPath("$.questions[0].questionText").value(question))
                .andExpect(jsonPath("$.questions[0].selectedOption.text").value(answer))
                .andExpect(jsonPath("$.questions[0].correctOption.text").value(answer))
                .andExpect(jsonPath("$.questions[0].awardedScore").value(score));
    }

    @Then("the official attempt {string} review identifies the version from before the edit")
    public void verifyOriginalAttemptVersion(String alias) throws Exception {
        assertEquals(requireVersion(originalVersion), body(review(alias)).path("testVersion"));
    }

    @Then("the official attempt {string} review identifies the version returned by the edit")
    public void verifyNewAttemptVersion(String alias) throws Exception {
        assertEquals(requireVersion(body(editResponse).at("/officialEdit/version")), body(review(alias)).path("testVersion"));
    }

    @After("@US-ADM-10")
    public void cleanupEditFixtures() {
        if (testUri != null) {
            jdbc.update("DELETE FROM audit_entry WHERE target IN (?, ?)", testUri, "PATCH " + testUri);
        }
        if (administrator != null) {
            users.deleteById(administrator.getId());
        }
    }

    private AnswerOption option(String test, int position) {
        Long questionId = participation.fixtureQuestion(test, 1).getId();
        return options.listByQuestionId(questionId).get(position - 1);
    }

    private void edit(String uri, Map<String, ?> changes) throws Exception {
        editResponse = request(patch(uri).contentType(MediaType.APPLICATION_JSON)
                .content(steps.mapper.writeValueAsString(changes)));
        steps.result = editResponse;
    }

    private ResultActions readTest() throws Exception {
        return request(get(testUri)).andExpect(status().isOk());
    }

    private ResultActions review(String alias) throws Exception {
        String path = participation.submittedAttemptUri(alias).getPath() + "/review";
        return request(get(path)).andExpect(status().isOk());
    }

    private ResultActions request(MockHttpServletRequestBuilder request) throws Exception {
        return steps.mockMvc.perform(request.accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return steps.mapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private JsonNode requireVersion(JsonNode version) {
        assertFalse(version.isMissingNode() || version.isNull(), "The response identifies the official test version");
        return version;
    }
}
