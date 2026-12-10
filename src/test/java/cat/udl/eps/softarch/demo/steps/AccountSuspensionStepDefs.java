package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.domain.Question;
import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
import cat.udl.eps.softarch.demo.repository.SubjectRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.function.Executable;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class AccountSuspensionStepDefs {
    private static final String SUSPENSION_CHANGES = "/account-suspension-changes";
    private static final Set<String> SUSPENSION_ACTIONS = Set.of("ACCOUNT_SUSPENDED", "ACCOUNT_REACTIVATED");

    private final StepDefs steps;
    private final UserRepository users;
    private final SubjectRepository subjects;
    private final TestRepository tests;
    private final QuestionRepository questions;
    private final AnswerOptionRepository options;
    private final RecoveryTestConfiguration.TestMailbox mailbox;
    private final Clock clock;

    private User publicStudent;
    private Test publicTest;
    private AnswerOption publicOption;
    private int questionStatus;
    private int answerOptionStatus;
    private final Map<String, Integer> directResponses = new LinkedHashMap<>();
    private final Map<String, Boolean> listingMatches = new LinkedHashMap<>();

    public AccountSuspensionStepDefs(StepDefs steps, UserRepository users, SubjectRepository subjects,
                                      TestRepository tests, QuestionRepository questions, AnswerOptionRepository options,
                                      RecoveryTestConfiguration.TestMailbox mailbox, Clock clock) {
        this.steps = steps;
        this.users = users;
        this.subjects = subjects;
        this.tests = tests;
        this.questions = questions;
        this.options = options;
        this.mailbox = mailbox;
        this.clock = clock;
    }

    @Given("the account {string} starts {word}")
    public void startInState(String username, String state) {
        User user = findUser(username);
        user.setSuspended(isSuspended(state));
        users.save(user);
    }

    @Given("{string} has a public profile and a published public custom test")
    public void createPublicContent(String username) {
        User student = findUser(username);
        student.setProfilePublic(true);
        publicStudent = users.save(student);

        Subject subject = new Subject();
        subject.setName("Suspension subject");
        Test test = new Test();
        test.setTitle("Moderated student practice");
        test.setAuthor(publicStudent);
        test.setSubject(subjects.save(subject));
        test.setTestType(Test.TestType.CUSTOM);
        test.setStatus(Test.Status.PUBLISHED);
        test.setIsPublic(true);
        test.setPublishedAt(clock.instant());
        publicTest = tests.save(test);
    }

    @Given("the public custom test has a question and answer option")
    public void addQuestionAndAnswer() {
        Question question = new Question();
        question.setTest(publicTest);
        question.setQuestionText("Example practice question");

        AnswerOption option = new AnswerOption();
        option.setQuestion(questions.save(question));
        option.setOptionText("Example answer");
        publicOption = options.save(option);
    }

    @When("I follow the links to the custom test question and answer option")
    public void getTestContentLinks() throws Exception {
        questionStatus = read(get(publicOption.getQuestion().getUri())).getStatus();
        answerOptionStatus = read(get(publicOption.getUri())).getStatus();
    }

    @Then("both content links return {int}")
    public void expectContentLinksStatus(int expected) {
        assertAll(() -> assertEquals(expected, questionStatus, "Question link"),
                () -> assertEquals(expected, answerOptionStatus, "Answer option link"));
    }

    @When("I try to suspend {string} through a profile update")
    public void updateSuspensionInProfile(String username) throws Exception {
        steps.result = steps.mockMvc.perform(patch(findUser(username).getUri())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"suspended\":true}")
                .with(AuthenticationStepDefs.authenticate()));
    }

    @When("I request account {word} for {string} with reason {string} and confirmation {string}")
    public void requestAccountChange(String operation, String username, String reason, String confirmed) throws Exception {
        boolean suspend = switch (operation) {
            case "suspension" -> true;
            case "reactivation" -> false;
            default -> throw new IllegalArgumentException("Unexpected account operation: " + operation);
        };
        sendChange(username, suspend, reason, confirmed);
    }

    @When("I request account reactivation for {string} with confirmation {string}")
    public void requestReactivation(String username, String confirmed) throws Exception {
        sendChange(username, false, "", confirmed);
    }

    @Then("the account {string} remains {word}")
    public void expectState(String username, String state) {
        assertEquals(isSuspended(state), findUser(username).isSuspended(), "Stored suspension status for " + username);
    }

    @Then("a suspension email with reason {string} is sent to {string}")
    public void expectSuspensionEmail(String reason, String recipient) throws InterruptedException {
        var message = mailbox.messages.poll(5, TimeUnit.SECONDS);
        assertNotNull(message, "Suspension email");
        assertArrayEquals(new String[]{recipient}, message.getTo());
        assertNotNull(message.getText(), "Suspension email text");
        assertTrue(message.getText().contains(reason), "The email should include the suspension reason");
    }

    @When("I look up the student's profile and custom test")
    public void getPublicContent() throws Exception {
        String username = publicStudent.getUsername();
        String title = publicTest.getTitle();
        directResponses.clear();
        listingMatches.clear();

        directResponses.put("public profile", read(get("/users/search/publicProfile")
                .queryParam("username", username)).getStatus());
        directResponses.put("direct user link", read(get(publicStudent.getUri())).getStatus());
        directResponses.put("direct test link", read(get(publicTest.getUri())).getStatus());

        checkListing("user search", get("/users/search/findByUsernameContaining").queryParam("text", username),
                "users", "username", username);
        checkListing("test collection", get("/tests"), "tests", "title", title);
        checkListing("title search", get("/tests/search/findByTitleContaining").queryParam("text", title),
                "tests", "title", title);
        checkListing("catalog", get("/tests/search/catalog"), "tests", "title", title);
        checkListing("catalog by popularity", get("/tests/search/catalogByPopularity"), "tests", "title", title);
        checkListing("subject page", get("/tests/search/findPublicPublishedBySubject")
                .queryParam("subject", publicTest.getSubject().getUri()), "tests", "title", title);
    }

    @Then("the student's profile and custom test are visible")
    public void expectPublicContent() {
        expectVisibility(true);
    }

    @Then("the student's profile and custom test are hidden")
    public void expectHiddenContent() {
        expectVisibility(false);
    }

    @Then("the suspension audit records {string} by {string} for {string}")
    public void expectAudit(String action, String actor, String username) throws Exception {
        findAuditEntry(action, actor, username);
    }

    @Then("the suspension audit records {string} by {string} for {string} with reason {string}")
    public void expectAuditWithReason(String action, String actor, String username, String reason) throws Exception {
        assertEquals(reason, findAuditEntry(action, actor, username).path("reason").asString());
    }

    @Then("there is no successful suspension change in the audit log for {string}")
    public void expectNoSuccessfulAudit(String username) throws Exception {
        assertTrue(auditEntriesFor(username).isEmpty(), "Rejected changes must not be audited as successful");
    }

    private void sendChange(String username, boolean suspended, String reason, String confirmed) throws Exception {
        var body = steps.mapper.createObjectNode().put("userId", findUser(username).getId()).put("suspended", suspended);
        if (!reason.isEmpty()) {
            body.put("reason", reason);
        }
        if (!confirmed.isEmpty()) {
            body.put("confirmed", Boolean.parseBoolean(confirmed));
        }
        steps.result = steps.mockMvc.perform(post(SUSPENSION_CHANGES)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .content(steps.mapper.writeValueAsString(body))
                .with(AuthenticationStepDefs.authenticate()));
    }

    private void expectVisibility(boolean visible) {
        List<Executable> checks = new ArrayList<>();
        directResponses.forEach((path, response) ->
                checks.add(() -> assertEquals(visible ? 200 : 404, response, path)));
        listingMatches.forEach((path, match) -> checks.add(() -> assertEquals(visible, match, path)));
        assertAll(checks);
    }

    private void checkListing(String label, MockHttpServletRequestBuilder request, String relation,
                              String field, String expected) throws Exception {
        var response = read(request.queryParam("size", "100"));
        assertEquals(200, response.getStatus(), label);
        var results = steps.mapper.readTree(response.getContentAsString()).path("_embedded").path(relation);
        assertTrue(results.isMissingNode() || results.isArray(), label + " collection");
        listingMatches.put(label, results.valueStream().anyMatch(row -> expected.equals(row.path(field).asString())));
    }

    private MockHttpServletResponse read(MockHttpServletRequestBuilder request) throws Exception {
        return steps.mockMvc.perform(request.accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate())).andReturn().getResponse();
    }

    private JsonNode findAuditEntry(String action, String actor, String username) throws Exception {
        var matches = auditEntriesFor(username).stream()
                .filter(entry -> action.equals(entry.path("action").asString()))
                .toList();
        assertEquals(1, matches.size(), action + " entries for " + username);
        var entry = matches.getFirst();
        assertEquals(actor, entry.path("actor").asString());
        assertEquals(clock.instant(), Instant.parse(entry.path("occurredAt").asString()), "Audit timestamp");
        assertFalse(entry.path("reason").asString("").isBlank(), "Audit reason");
        return entry;
    }

    private List<JsonNode> auditEntriesFor(String username) throws Exception {
        var response = steps.result.andExpect(status().isOk()).andReturn().getResponse();
        String target = findUser(username).getUri();
        return steps.mapper.readTree(response.getContentAsString()).path("_embedded").path("auditEntries")
                .valueStream()
                .filter(entry -> SUSPENSION_ACTIONS.contains(entry.path("action").asString()))
                .filter(entry -> target.equals(entry.path("target").asString()))
                .toList();
    }

    private static boolean isSuspended(String state) {
        return switch (state) {
            case "active" -> false;
            case "suspended" -> true;
            default -> throw new IllegalArgumentException("Unexpected suspension state: " + state);
        };
    }

    private User findUser(String username) {
        return users.findByUsername(username).orElseThrow();
    }
}
