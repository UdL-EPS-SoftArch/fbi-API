package cat.udl.eps.softarch.demo.steps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.repository.SubjectRepository;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.time.Instant;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

public class ConfirmSensitiveActionsStepDefs {
    private final StepDefs steps;
    private final SubjectRepository subjects;
    private final TestRepository tests;
    private final TestAttemptRepository attempts;
    private final UserRepository users;

    private Subject subject;
    private Test test;
    private Long attemptId;

    public ConfirmSensitiveActionsStepDefs(StepDefs steps, SubjectRepository subjects, TestRepository tests,
                                           TestAttemptRepository attempts, UserRepository users) {
        this.steps = steps;
        this.subjects = subjects;
        this.tests = tests;
        this.attempts = attempts;
        this.users = users;
    }

    @Given("the sensitive action subject is {string}")
    public void createSubject(String name) {
        subject = new Subject();
        subject.setName(name);
        subject = subjects.save(subject);
    }

    @Given("that subject has a {string} {string} test")
    public void createTest(String status, String type) {
        test = new Test();
        test.setTitle("Sensitive action exam");
        test.setSubject(subject);
        test.setTestType(Test.TestType.valueOf(type));
        test.setStatus(Test.Status.valueOf(status));
        test.setAuthor(users.findByUsername(test.getTestType() == Test.TestType.OFFICIAL ? "admin" : "demo")
                .orElseThrow());
        if (test.getStatus() == Test.Status.PUBLISHED) {
            test.setIsPublic(true);
            test.setPublishedAt(Instant.now());
        }
        test = tests.save(test);
    }

    @Given("a student has submitted an attempt on that test")
    public void createSubmittedAttempt() {
        Instant submission = Instant.now();
        TestAttempt attempt = new TestAttempt();
        attempt.setTest(test);
        attempt.setUser(users.findByUsername("demo").orElseThrow());
        attempt.setStatus(TestAttempt.Status.SUBMITTED);
        attempt.setScore(0);
        attempt.setStartedAt(submission.minusSeconds(60));
        attempt.setSubmittedAt(submission);
        attemptId = attempts.save(attempt).getId();
    }

    @When("I delete that subject with flag {string} and confirmation {string}")
    public void deleteSubject(String flag, String confirmation) throws Exception {
        var deletion = delete(subject.getUri());
        if (!confirmation.isEmpty()) {
            deletion.queryParam("confirmation", confirmation);
        }
        perform(deletion, flag);
    }

    @When("I archive that subject via {string} with flag {string}")
    public void archiveSubject(String method, String flag) throws Exception {
        var body = steps.mapper.createObjectNode().put("name", subject.getName()).put("active", false);
        perform(request(HttpMethod.valueOf(method), subject.getUri())
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .content(steps.mapper.writeValueAsString(body)), flag);
    }

    @When("I delete that test with flag {string}")
    public void deleteTest(String flag) throws Exception {
        perform(delete(test.getUri()), flag);
    }

    @When("I withdraw that test via {string} with flag {string}")
    public void withdrawTest(String method, String flag) throws Exception {
        var body = steps.mapper.createObjectNode()
                .put("title", test.getTitle())
                .put("subject", subject.getUri())
                .put("author", test.getAuthor().getUri())
                .put("testType", test.getTestType().name())
                .put("status", Test.Status.WITHDRAWN.name())
                .put("isPublic", test.getIsPublic());
        if (test.getTestType() == Test.TestType.CUSTOM) {
            body.put("moderationReason", "Contains copied exam material");
        }
        perform(request(HttpMethod.valueOf(method), test.getUri())
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .content(steps.mapper.writeValueAsString(body)), flag);
    }

    @Then("the sensitive action test remains {string} with an attempt count of {int}")
    public void verifyTestState(String status, int attemptCount) {
        var stored = tests.findSnapshotById(test.getId()).orElseThrow();
        assertEquals(Test.Status.valueOf(status), stored.getStatus());
        assertEquals(attemptCount, attempts.countByTest(test));
        if (attemptId != null) {
            var storedAttempt = attempts.findSnapshotById(attemptId).orElseThrow();
            assertEquals(test.getId(), storedAttempt.getTestId());
            assertEquals(TestAttempt.Status.SUBMITTED, storedAttempt.getStatus());
        }
    }

    @Then("the sensitive action test has been deleted")
    public void verifyTestDeleted() {
        assertTrue(tests.findSnapshotById(test.getId()).isEmpty());
    }

    @After("@US-ADM-03")
    public void cleanup() {
        if (attemptId != null) {
            attempts.deleteById(attemptId);
        }
        if (test != null) {
            tests.deleteById(test.getId());
        }
        if (subject != null) {
            subjects.deleteById(subject.getId());
        }
    }

    private void perform(MockHttpServletRequestBuilder request, String flag) throws Exception {
        if (!flag.isEmpty()) {
            request.queryParam("confirmed", flag);
        }
        steps.result = steps.mockMvc.perform(request.with(AuthenticationStepDefs.authenticate()));
    }
}
