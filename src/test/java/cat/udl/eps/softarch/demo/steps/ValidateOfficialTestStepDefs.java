package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.json.JSONObject;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class ValidateOfficialTestStepDefs {
    private static final String UPDATED_TEXT = "Content edited after review";

    private final StepDefs steps;
    private final TestRepository tests;
    private final QuestionRepository questions;
    private final AnswerOptionRepository options;
    private final JdbcTemplate jdbc;
    private List<Map<String, Object>> rankingsBefore;
    private Instant validationStartedAt;
    private Instant validationFinishedAt;
    private String editedTestUri;
    private String editedResourceUri;
    private String editedField;

    public ValidateOfficialTestStepDefs(StepDefs steps, TestRepository tests, QuestionRepository questions,
                                        AnswerOptionRepository options, JdbcTemplate jdbc) {
        this.steps = steps;
        this.tests = tests;
        this.questions = questions;
        this.options = options;
        this.jdbc = jdbc;
    }

    @When("I open the test for validation {string}")
    public void openTest(String title) throws Exception {
        steps.result = perform(get(testUri(title)));
    }

    @Given("I remember the global and subject rankings before the review preview")
    public void rememberRankings() {
        rankingsBefore = rankings();
    }

    @Then("The global and subject rankings are unchanged by the review preview")
    public void rankingsAreUnchanged() {
        assertEquals(rankingsBefore, rankings());
    }

    @When("I mark test {string} as validated")
    public void markValidated(String title) throws Exception {
        var request = post("/test-validations").contentType(MediaType.APPLICATION_JSON)
                .content(new JSONObject().put("test", testUri(title)).toString());
        validationStartedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        steps.result = perform(request);
        validationFinishedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    }

    @Then("The official draft {string} records validation by {string} at the time of the request")
    public void validationIsRecorded(String title, String reviewer) throws Exception {
        JSONObject test = read(testUri(title));
        assertEquals("DRAFT", test.getString("status"));
        assertEquals(reviewer, test.getString("validatedBy"));
        Instant validatedAt = Instant.parse(test.getString("validatedAt")).truncatedTo(ChronoUnit.SECONDS);
        assertTrue(!validatedAt.isBefore(validationStartedAt) && !validatedAt.isAfter(validationFinishedAt),
                () -> "Validation timestamp outside the request window: " + validatedAt);
    }

    @When("I send different validation metadata in an update to {string}")
    public void editValidationMetadata(String title) throws Exception {
        JSONObject changes = new JSONObject().put("validatedBy", "admin")
                .put("validatedAt", "2000-01-01T00:00:00Z");
        steps.result = perform(patch(testUri(title)).contentType(MediaType.APPLICATION_JSON)
                .content(changes.toString()));
    }

    @When("I edit the {string} of the reviewed test {string}")
    public void editReviewedContent(String field, String title) throws Exception {
        var test = tests.findByTitle(title).getFirst();
        var question = questions.listByTestId(test.getId()).getFirst();
        editedTestUri = test.getUri();
        editedField = field;
        editedResourceUri = switch (field) {
            case "title" -> editedTestUri;
            case "questionText" -> question.getUri();
            case "optionText" -> options.listByQuestionId(question.getId()).getFirst().getUri();
            default -> throw new IllegalArgumentException("Unsupported edit field: " + field);
        };
        perform(patch(editedResourceUri).contentType(MediaType.APPLICATION_JSON)
                .content(new JSONObject().put(field, UPDATED_TEXT).toString())).andExpect(status().isOk());
    }

    @Then("The review content edit is saved")
    public void editIsSaved() throws Exception {
        assertEquals(UPDATED_TEXT, read(editedResourceUri).getString(editedField));
    }

    @Then("The reviewed test no longer has a recorded validation")
    public void validationIsCleared() throws Exception {
        JSONObject test = read(editedTestUri);
        assertEquals("DRAFT", test.getString("status"));
        assertTrue(test.isNull("validatedBy"), "The validator should be cleared");
        assertTrue(test.isNull("validatedAt"), "The validation timestamp should be cleared");
    }

    private String testUri(String title) {
        return tests.findByTitle(title).getFirst().getUri();
    }

    private List<Map<String, Object>> rankings() {
        return jdbc.queryForList("""
                SELECT leaderboard_type, user_id, subject_id, period_id, score, rank_position
                FROM leaderboard
                WHERE leaderboard_type IN ('GLOBAL', 'SUBJECT')
                ORDER BY id
                """);
    }

    private JSONObject read(String uri) throws Exception {
        return new JSONObject(perform(get(uri)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return steps.mockMvc.perform(request.accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }
}
