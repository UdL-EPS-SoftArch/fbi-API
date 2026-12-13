package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Badge;
import cat.udl.eps.softarch.demo.domain.Report;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.repository.BadgeRepository;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
import cat.udl.eps.softarch.demo.repository.ReportRepository;
import cat.udl.eps.softarch.demo.repository.SubjectRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class AdministrativeAuditLogStepDefs {
    private static final String LOG_PATH = "/auditEntries";
    private static final String FILTER_PATH = LOG_PATH + "/search/filter";

    private final StepDefs steps;
    private final TestRepository tests;
    private final BadgeRepository badges;
    private final QuestionRepository questions;
    private final ReportRepository reports;
    private final SubjectRepository subjects;
    private final UserRepository users;
    private final RecoveryTestConfiguration.MutableClock clock;

    private String target;
    private JsonNode lastEntry;
    private JsonNode originalEntry;

    public AdministrativeAuditLogStepDefs(StepDefs steps, TestRepository tests, BadgeRepository badges,
                                          QuestionRepository questions,
                                          ReportRepository reports, SubjectRepository subjects, UserRepository users,
                                          RecoveryTestConfiguration.MutableClock clock) {
        this.steps = steps;
        this.tests = tests;
        this.badges = badges;
        this.questions = questions;
        this.reports = reports;
        this.subjects = subjects;
        this.users = users;
        this.clock = clock;
    }

    @Given("the audit target is test {string}")
    public void selectTest(String title) {
        target = findTest(title).getUri();
    }

    @Given("the audit target is subject {string}")
    public void selectSubject(String name) {
        target = subjects.findByName(name).getFirst().getUri();
    }

    @Given("the audit target is the first question of test {string}")
    public void selectFirstQuestion(String title) {
        target = questions.listByTestId(findTest(title).getId()).getFirst().getUri();
    }

    @Given("the audit target is test {string} already in status {string}")
    public void selectTestInStatus(String title, String status) {
        Test test = findTest(title);
        test.setStatus(Test.Status.valueOf(status));
        test.setIsPublic(true);
        test.setPublishedAt(clock.instant());
        target = tests.save(test).getUri();
    }

    @Given("a badge is the audit target")
    public void selectBadge() {
        Badge badge = new Badge();
        badge.setName("Audit existing badge");
        badge.setRequirementType("OFFICIAL_TESTS_COMPLETED");
        badge.setRequirementValue(1);
        target = badges.save(badge).getUri();
    }

    @Given("a pending report is the audit target")
    public void selectPendingReport() {
        Report report = new Report();
        report.setReporter(users.findByUsername("demo").orElseThrow());
        report.setReason("Broken link");
        target = reports.save(report).getUri();
    }

    @When("I send audit operation {string} to {string} with body {string}")
    public void sendAuditOperation(String method, String path, String body) throws Exception {
        String resolvedPath = path.contains("{target}") ? path.replace("{target}", target) : path;
        if (body.contains("{target}")) {
            body = body.replace("{target}", target);
        }
        send(HttpMethod.valueOf(method), resolvedPath, body, AuthenticationStepDefs.authenticate());
        if ("POST".equals(method) && "/badges".equals(path)
                && steps.result.andReturn().getResponse().getStatus() == 201) {
            target = createdUri();
        }
    }

    @When("I read the audit log")
    public void readAuditLog() throws Exception {
        requestAuditPath(LOG_PATH);
    }

    @When("I request the audit path {string}")
    public void requestAuditPath(String path) throws Exception {
        read(get(path));
    }

    @When("I filter the audit log by actor {string}, action {string}, from {string} and to {string}")
    public void filterAuditLog(String actor, String action, String from, String to) throws Exception {
        var request = get(FILTER_PATH);
        Map.of("actor", actor, "action", action, "from", from, "to", to).forEach((name, value) -> {
            if (!value.isEmpty()) {
                request.queryParam(name, value);
            }
        });
        read(request);
    }

    @When("I read the first audit page with size {int}")
    public void readAuditPage(int size) throws Exception {
        read(get(LOG_PATH).queryParam("page", "0").queryParam("size", String.valueOf(size)));
    }

    @Given("administrators have recorded badge changes at distinct times")
    public void recordBadgeChanges() throws Exception {
        createBadge("early", "admin");
        clock.advanceSeconds(60);
        String middleBadge = createBadge("middle", "admin");
        send(HttpMethod.PATCH, middleBadge, "{\"isActive\":false}", httpBasic("admin", "password"));
        steps.result.andExpect(status().isOk());
        createBadge("reviewer", "audit-reviewer");
        clock.advanceSeconds(60);
        createBadge("late", "admin");
    }

    @Given("I created an audited badge and read its audit entry")
    public void rememberAuditEntry() throws Exception {
        target = createBadge("immutable", "admin");
        readAuditLog();
        originalEntry = findEntry("BADGE_CREATED", "admin", target);
    }

    @When("I try to modify the audit log with {string}")
    public void mutateAuditLog(String method) throws Exception {
        HttpMethod verb = HttpMethod.valueOf(method);
        String path = HttpMethod.POST.equals(verb)
                ? LOG_PATH
                : URI.create(originalEntry.path("_links").path("self").path("href").asString()).getPath();
        assertFalse(path.isBlank(), "Audit entry self link");
        String body = steps.mapper.writeValueAsString(Map.of(
                "actor", "admin",
                "action", "BADGE_CREATED",
                "target", target,
                "occurredAt", clock.instant().toString(),
                "reason", "Forged audit entry"));
        send(verb, path, body, AuthenticationStepDefs.authenticate());
    }

    @Then("the audit log records {string} by {string} for that target")
    public void expectEntry(String action, String actor) throws Exception {
        lastEntry = findEntry(action, actor, target);
    }

    @Then("the audit log records a denied attempt to {string} by {string}")
    public void expectDeniedAttempt(String operation, String actor) throws Exception {
        String targetRoute = operation.endsWith(" {target}")
                ? operation.replace("{target}", target) : operation;
        findEntry("ACCESS_DENIED", actor, targetRoute);
    }

    @Then("the audit log contains no denied attempt to {string}")
    public void expectNoDeniedAttempt(String operation) throws Exception {
        assertFalse(entries(auditResponse()).stream()
                .anyMatch(entry -> "ACCESS_DENIED".equals(entry.path("action").asString())
                        && operation.equals(entry.path("target").asString())));
    }

    @Then("that audit entry has reason {string}")
    public void expectReason(String reason) {
        assertEquals(reason, lastEntry.path("reason").asString());
    }

    @Then("the audit log has no {string} entry for that target")
    public void expectNoEntry(String action) throws Exception {
        assertFalse(entries(auditResponse()).stream().anyMatch(entry ->
                action.equals(entry.path("action").asString()) && target.equals(entry.path("target").asString())),
                () -> "Unexpected " + action + " entry for " + target);
    }

    @Then("the audit results contain exactly {string}")
    public void expectFilteredEntries(String expected) throws Exception {
        List<String> expectedEntries = Arrays.stream(expected.split(","))
                .map(pair -> {
                    String[] fields = pair.split(":", 2);
                    return badges.findByName("Audit badge " + fields[0]).getFirst().getUri() + ":" + fields[1];
                })
                .sorted()
                .toList();
        JsonNode response = auditResponse();
        List<String> actualEntries = entries(response).stream()
                .map(entry -> entry.path("target").asString() + ":" + entry.path("action").asString())
                .sorted()
                .toList();
        assertEquals(expectedEntries, actualEntries);
        assertEquals(expectedEntries.size(), response.path("page").path("totalElements").asInt(-1),
                "Total entries matching the filters");
    }

    @Then("the audit page contains {int} entry and reports {int} total entries")
    public void expectAuditPage(int pageSize, int total) throws Exception {
        JsonNode response = auditResponse();
        assertEquals(pageSize, entries(response).size(), "Entries returned on the page");
        assertEquals(total, response.path("page").path("totalElements").asInt(-1), "Total entries across pages");
    }

    @Then("the audit log retains the original entry without forged entries")
    public void verifyUnchangedEntry() throws Exception {
        assertEquals(originalEntry, findEntry("BADGE_CREATED", "admin", target));
        assertFalse(entries(auditResponse()).stream()
                .anyMatch(entry -> "Forged audit entry".equals(entry.path("reason").asString())));
    }

    private JsonNode findEntry(String action, String actor, String expectedTarget) throws Exception {
        List<JsonNode> matches = entries(auditResponse()).stream()
                .filter(entry -> action.equals(entry.path("action").asString()))
                .filter(entry -> actor.equals(entry.path("actor").asString()))
                .filter(entry -> expectedTarget.equals(entry.path("target").asString()))
                .toList();
        assertEquals(1, matches.size(), () -> "Entries for " + action + " by " + actor + " on " + expectedTarget);
        JsonNode entry = matches.getFirst();
        assertEquals(clock.instant(), Instant.parse(entry.path("occurredAt").asString()), "Audit timestamp");
        assertFalse(entry.path("reason").asString("").isBlank(), "Audit reason");
        return entry;
    }

    private String createBadge(String name, String actor) throws Exception {
        String body = steps.mapper.writeValueAsString(Map.of(
                "name", "Audit badge " + name,
                "requirementType", "OFFICIAL_TESTS_COMPLETED",
                "requirementValue", 1));
        send(HttpMethod.POST, "/badges", body, httpBasic(actor, "password"));
        steps.result.andExpect(status().isCreated());
        return createdUri();
    }

    private String createdUri() {
        String location = steps.result.andReturn().getResponse().getHeader(HttpHeaders.LOCATION);
        assertNotNull(location, "Created resource location");
        return URI.create(location).getPath();
    }

    private Test findTest(String title) {
        return tests.findByTitle(title).getFirst();
    }

    private void read(MockHttpServletRequestBuilder request) throws Exception {
        steps.result = steps.mockMvc.perform(request.accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    private void send(HttpMethod method, String path, String body, RequestPostProcessor authentication)
            throws Exception {
        var request = request(method, path).with(authentication);
        if (!HttpMethod.DELETE.equals(method)) {
            request.accept(MediaType.APPLICATION_JSON).contentType(MediaType.APPLICATION_JSON).content(body);
        }
        steps.result = steps.mockMvc.perform(request);
    }

    private JsonNode auditResponse() throws Exception {
        var response = steps.result.andExpect(status().isOk()).andReturn().getResponse();
        return steps.mapper.readTree(response.getContentAsString());
    }

    private List<JsonNode> entries(JsonNode document) {
        List<JsonNode> entries = new ArrayList<>();
        JsonNode collection = document.path("_embedded").path("auditEntries");
        assertTrue(collection.isMissingNode() || collection.isArray(), "Audit entries must be an array");
        collection.forEach(entries::add);
        return entries;
    }
}
