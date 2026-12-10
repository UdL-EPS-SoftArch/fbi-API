package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class CorrectLeaderboardStepDefs {
    private static final String OFFICIAL_EXAM = "Official exam";
    private static final List<String> STUDENTS = List.of("student", "rival", "custom-only");
    private static final List<String> IMPACT_FIELDS = List.of(
            "scoreBefore", "scoreAfter", "globalRankBefore", "globalRankAfter",
            "subjectRankBefore", "subjectRankAfter");

    private final StepDefs steps;
    private final SubjectLeaderboardParticipationStepDefs participation;
    private final AnswerOptionRepository options;
    private final CloseLeaderboardPeriodStepDefs closure;
    private final Clock clock;
    private Long correctionId;

    public CorrectLeaderboardStepDefs(StepDefs steps, SubjectLeaderboardParticipationStepDefs participation,
                                      AnswerOptionRepository options, CloseLeaderboardPeriodStepDefs closure,
                                      Clock clock) {
        this.steps = steps;
        this.participation = participation;
        this.options = options;
        this.closure = closure;
        this.clock = clock;
    }

    @When("I request a REGRADE correction with option {int} of question {int} and confirmation {string}")
    public void requestRegrade(int option, int optionQuestion, String confirmation) throws Exception {
        startCorrection("REGRADE", 1, option(optionQuestion, option).getId(), confirmation);
    }

    @When("I request an annulment of question {int}")
    public void requestAnnulment(int question) throws Exception {
        startCorrection("ANNUL", question, null, "");
    }

    private void startCorrection(String mode, int question, Long correctOptionId, String confirmation)
            throws Exception {
        var body = new LinkedHashMap<String, Object>(Map.of(
                "testId", participation.fixtureTest(OFFICIAL_EXAM).getId(),
                "questionId", participation.fixtureQuestion(OFFICIAL_EXAM, question).getId(),
                "periodId", closure.rememberedPeriodId(),
                "mode", mode));
        if (correctOptionId != null) {
            body.put("correctOptionId", correctOptionId);
        }
        if (!confirmation.isEmpty()) {
            body.put("confirmation", confirmation);
        }

        steps.result = sendCommand("/leaderboard-corrections", body);
        if (steps.result.andReturn().getResponse().getStatus() == 201) {
            var id = responseBody(steps.result).path("id");
            assertTrue(id.isIntegralNumber() && id.asLong() > 0, "A preview must identify the stored correction");
            correctionId = id.asLong();
        }
    }

    @When("I apply the previewed correction with reason {string}")
    public void applyCorrection(String reason) throws Exception {
        steps.result = sendCommand("/leaderboard-correction-applications",
                Map.of("correctionId", correctionId, "reason", reason));
    }

    @When("I cancel the previewed correction")
    public void cancelCorrection() throws Exception {
        steps.result = sendCommand("/leaderboard-correction-cancellations", Map.of("correctionId", correctionId));
    }

    @When("{string} submits the official exam with option {int} of question {int} as {string}")
    public void submitWithOption(String student, int selected, int question, String alias) throws Exception {
        participation.submitWithOptions(student, OFFICIAL_EXAM, List.of(option(question, selected)), alias);
    }

    @Then("the correction preview shows")
    public void expectImpact(DataTable table) throws Exception {
        JsonNode preview = responseBody(steps.result.andExpect(status().isCreated()));
        List<Map<String, String>> expected = table.asMaps();
        assertEquals(expected.size(), preview.path("affectedStudents").asInt(-1));
        JsonNode changes = preview.path("changes");
        assertTrue(changes.isArray(), "The preview must contain a list of changes");
        assertEquals(expected.size(), changes.size());
        for (Map<String, String> row : expected) {
            String username = participation.fixtureUsername(row.get("student"));
            List<JsonNode> matches = changes.valueStream()
                    .filter(change -> username.equals(change.path("username").asString()))
                    .toList();
            assertEquals(1, matches.size(), "Preview rows for " + row.get("student"));
            JsonNode change = matches.getFirst();
            for (String field : IMPACT_FIELDS) {
                assertEquals(Integer.parseInt(row.get(field)), change.path(field).asInt(-1),
                        row.get("student") + " " + field);
            }
        }
    }

    @Then("the correction attempt {string} has score {int} and counters {int} correct, {int} incorrect, {int} unanswered")
    public void expectAttempt(String alias, int score, int correct, int incorrect, int unanswered) throws Exception {
        participation.submittedAttempt(alias)
                .andExpect(jsonPath("$.score").value(score))
                .andExpect(jsonPath("$.correctCount").value(correct))
                .andExpect(jsonPath("$.incorrectCount").value(incorrect))
                .andExpect(jsonPath("$.unansweredCount").value(unanswered));
    }

    @Then("the correction audit records {string} and reason {string}")
    public void expectAudit(String actor, String reason) throws Exception {
        List<JsonNode> corrections = correctionAuditEntries();
        assertEquals(1, corrections.size(), "Successful correction audit entries for this test");
        JsonNode entry = corrections.getFirst();
        assertEquals(actor, entry.path("actor").asString());
        assertEquals(reason, entry.path("reason").asString());
        assertEquals(clock.instant(), Instant.parse(entry.path("occurredAt").asString()));
    }

    @Then("the correction has no audit entry or notifications")
    public void expectNoSideEffects() throws Exception {
        assertTrue(correctionAuditEntries().isEmpty(), "Unexpected successful correction audit entry");
        for (String student : STUDENTS) {
            expectNotificationCount(student, 0);
        }
    }

    @Then("only students {string} and {string} receive one correction notification each")
    public void expectNotifications(String first, String second) throws Exception {
        var recipients = List.of(first, second);
        for (String student : STUDENTS) {
            expectNotificationCount(student, recipients.contains(student) ? 1 : 0);
        }
    }

    private List<JsonNode> correctionAuditEntries() throws Exception {
        var request = get("/auditEntries").param("size", "200").param("sort", "id,desc");
        JsonNode audit = read(request, httpBasic("admin", "password"));
        String target = participation.fixtureTest(OFFICIAL_EXAM).getUri();
        return audit.path("_embedded").path("auditEntries").valueStream()
                .filter(row -> "LEADERBOARD_CORRECTED".equals(row.path("action").asString()))
                .filter(row -> target.equals(row.path("target").asString()))
                .toList();
    }

    private void expectNotificationCount(String student, int count) throws Exception {
        var request = get("/notifications");
        JsonNode result = read(request, httpBasic(participation.fixtureUsername(student), "password"));
        assertEquals(count, result.path("page").path("totalElements").asInt(-1), "Notifications for " + student);
        if (count > 0) {
            var notifications = result.path("_embedded").path("notifications");
            assertEquals(count, notifications.size());
            assertFalse(notifications.get(0).path("message").asString("").isBlank(), "Notification message");
        }
    }

    private AnswerOption option(int question, int option) {
        Long questionId = participation.fixtureQuestion(OFFICIAL_EXAM, question).getId();
        return options.listByQuestionId(questionId).get(option - 1);
    }

    private ResultActions sendCommand(String route, Map<String, Object> body) throws Exception {
        return steps.mockMvc.perform(post(route)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .content(steps.mapper.writeValueAsString(body))
                .with(AuthenticationStepDefs.authenticate()));
    }

    private JsonNode read(MockHttpServletRequestBuilder request, RequestPostProcessor credentials) throws Exception {
        return responseBody(steps.mockMvc.perform(request.accept(MediaType.APPLICATION_JSON).with(credentials))
                .andExpect(status().isOk()));
    }

    private JsonNode responseBody(ResultActions result) throws Exception {
        return steps.mapper.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
