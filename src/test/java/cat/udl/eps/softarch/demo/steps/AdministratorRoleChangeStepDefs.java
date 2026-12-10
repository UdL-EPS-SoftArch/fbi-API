package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.StreamSupport;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class AdministratorRoleChangeStepDefs {
    private static final String ROLE_CHANGES = "/administrator-role-changes";
    private static final String AUDIT_LOG = "/auditEntries";
    private static final String PASSWORD = "password";
    private static final String ROLE_GRANTED = "ADMIN_ROLE_GRANTED";
    private static final String ROLE_REVOKED = "ADMIN_ROLE_REVOKED";
    private static final Set<String> ROLE_ACTIONS = Set.of(ROLE_GRANTED, ROLE_REVOKED);

    private final StepDefs steps;
    private final UserRepository users;
    private final Clock clock;

    private String sessionToken;
    private List<Revocation> revocations;
    private Revocation successfulRevocation;

    public AdministratorRoleChangeStepDefs(StepDefs steps, UserRepository users, Clock clock) {
        this.steps = steps;
        this.users = users;
        this.clock = clock;
    }

    @Given("{string} starts with the {string} role for a role-change test")
    public void setInitialRole(String username, String role) {
        User user = findUser(username);
        user.setRole(User.Role.valueOf(role));
        users.save(user);
    }

    @Given("{string} has an existing Bearer session for a role-change test")
    public void startRoleChangeSession(String username) throws Exception {
        var response = steps.mockMvc.perform(post("/sessions")
                        .accept(MediaType.APPLICATION_JSON)
                        .with(httpBasic(username, PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn().getResponse();
        sessionToken = steps.mapper.readTree(response.getContentAsString()).path("token").asString("");
        assertFalse(sessionToken.isBlank(), "Session token");
    }

    @When("the role-change session requests its identity")
    public void requestSessionIdentity() throws Exception {
        getWithSession("/identity");
    }

    @When("the role-change session requests the audit log")
    public void requestSessionAuditLog() throws Exception {
        getWithSession(AUDIT_LOG);
    }

    @When("I request the {string} role for {string} with confirmation {string}")
    public void requestRoleChange(String role, String target, String confirmation) throws Exception {
        Long targetId = findUser(target).getId();
        steps.result = sendRoleChange(targetId, role, confirmation, AuthenticationStepDefs.authenticate());
    }

    @When("{string} and {string} concurrently request revocation of each other's role")
    public void revokeConcurrently(String first, String second) throws Exception {
        Long firstId = findUser(first).getId();
        Long secondId = findUser(second).getId();
        var start = new CyclicBarrier(2);
        var workers = Executors.newFixedThreadPool(2);
        try {
            var firstResult = workers.submit(() -> revoke(first, second, secondId, start));
            var secondResult = workers.submit(() -> revoke(second, first, firstId, start));
            revocations = List.of(firstResult.get(15, TimeUnit.SECONDS), secondResult.get(15, TimeUnit.SECONDS));
        } finally {
            workers.shutdownNow();
        }
    }

    @Then("one revocation succeeds and one administrator remains")
    public void expectSingleRevocation() {
        List<Integer> statuses = revocations.stream().map(Revocation::status).toList();
        var successful = revocations.stream().filter(result -> result.status() == 201).toList();
        assertEquals(1, successful.size(), () -> "Expected one revocation to succeed, got HTTP " + statuses);
        var rejected = revocations.stream().filter(result -> result.status() != 201).findFirst().orElseThrow();
        assertTrue(rejected.status() == 403 || rejected.status() == 409,
                () -> "Expected the other revocation to be rejected, got HTTP " + statuses);
        successfulRevocation = successful.getFirst();
        List<String> remainingAdmins = StreamSupport.stream(users.findAll().spliterator(), false)
                .filter(user -> user.getRole() == User.Role.ADMIN)
                .map(User::getUsername)
                .toList();
        assertEquals(List.of(successfulRevocation.actor()), remainingAdmins);
        assertEquals(User.Role.STUDENT, findUser(successfulRevocation.target()).getRole());
    }

    @When("the remaining administrator requests the audit log")
    public void requestAuditAsRemainingAdministrator() throws Exception {
        steps.result = steps.mockMvc.perform(get(AUDIT_LOG)
                .accept(MediaType.APPLICATION_JSON)
                .with(httpBasic(successfulRevocation.actor(), PASSWORD)));
    }

    @Then("the role-change audit records only the successful revocation")
    public void expectSingleRevocationAudit() throws Exception {
        expectRoleAudit(ROLE_REVOKED, successfulRevocation.actor(), successfulRevocation.target());
    }

    @Then("the role-change audit records {string} by {string} for {string}")
    public void expectRoleAudit(String action, String actor, String target) throws Exception {
        List<JsonNode> entries = roleAuditEntries();
        assertEquals(1, entries.size(), "Successful role-change audit entries");
        JsonNode entry = entries.getFirst();
        assertEquals(action, entry.path("action").asString());
        assertEquals(actor, entry.path("actor").asString());
        assertEquals(findUser(target).getUri(), entry.path("target").asString());
        assertEquals(clock.instant(), Instant.parse(entry.path("occurredAt").asString()), "Audit timestamp");
        assertFalse(entry.path("reason").asString("").isBlank(), "Audit reason");
    }

    @Then("there is no successful role-change audit for {string}")
    public void expectNoRoleAudit(String username) throws Exception {
        String target = findUser(username).getUri();
        assertFalse(roleAuditEntries().stream().anyMatch(entry -> target.equals(entry.path("target").asString())));
    }

    private Revocation revoke(String actor, String target, Long targetId, CyclicBarrier start) throws Exception {
        start.await(5, TimeUnit.SECONDS);
        var response = sendRoleChange(targetId, "STUDENT", "true", httpBasic(actor, PASSWORD))
                .andReturn().getResponse();
        return new Revocation(actor, target, response.getStatus());
    }

    private ResultActions sendRoleChange(Long targetId, String role, String confirmation,
                                         RequestPostProcessor authentication) throws Exception {
        var body = steps.mapper.createObjectNode().put("userId", targetId).put("role", role);
        if (!confirmation.isEmpty()) {
            body.put("confirmed", Boolean.parseBoolean(confirmation));
        }
        return steps.mockMvc.perform(post(ROLE_CHANGES)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .content(steps.mapper.writeValueAsString(body))
                .with(authentication));
    }

    private void getWithSession(String path) throws Exception {
        steps.result = steps.mockMvc.perform(get(path)
                .accept(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + sessionToken));
    }

    private List<JsonNode> roleAuditEntries() throws Exception {
        var response = steps.result.andExpect(status().isOk()).andReturn().getResponse();
        JsonNode collection = steps.mapper.readTree(response.getContentAsString()).path("_embedded").path("auditEntries");
        List<JsonNode> entries = new ArrayList<>();
        for (JsonNode entry : collection) {
            if (ROLE_ACTIONS.contains(entry.path("action").asString())) {
                entries.add(entry);
            }
        }
        return entries;
    }

    private User findUser(String username) {
        return users.findByUsername(username).orElseThrow();
    }

    private record Revocation(String actor, String target, int status) {
    }
}
