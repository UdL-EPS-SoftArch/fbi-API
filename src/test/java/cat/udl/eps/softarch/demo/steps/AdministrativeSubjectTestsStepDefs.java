package cat.udl.eps.softarch.demo.steps;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.SubjectRepository;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

public class AdministrativeSubjectTestsStepDefs {

    private final StepDefs steps;
    private final SubjectRepository subjects;
    private final TestRepository tests;
    private final TestAttemptRepository attempts;
    private final UserRepository users;
    private final Map<String, Subject> fixtureSubjects = new HashMap<>();
    private final Map<String, Test> fixtureTests = new HashMap<>();
    private final List<Long> fixtureAttempts = new ArrayList<>();
    private User student;

    public AdministrativeSubjectTestsStepDefs(StepDefs steps, SubjectRepository subjects, TestRepository tests,
                                              TestAttemptRepository attempts, UserRepository users) {
        this.steps = steps;
        this.subjects = subjects;
        this.tests = tests;
        this.attempts = attempts;
        this.users = users;
    }

    @Given("the administrative subject test fixtures exist")
    public void seedFixtures() {
        User admin = users.findByUsername("admin").orElseThrow();
        User newStudent = new User();
        newStudent.setUsername("subject-tests-student");
        newStudent.setEmail("subject-tests-student@example.org");
        newStudent.setPassword("password");
        newStudent.encodePassword();
        newStudent.setRole(User.Role.STUDENT);
        student = users.save(newStudent);

        for (String name : List.of("Algebra", "Geometry", "Physics")) {
            Subject subject = new Subject();
            subject.setName("US-ADM-07 " + name);
            fixtureSubjects.put(name, subjects.save(subject));
        }

        seedTest("Algebra", "Official draft", Test.TestType.OFFICIAL, Test.Status.DRAFT, admin);
        seedTest("Algebra", "Official published", Test.TestType.OFFICIAL, Test.Status.PUBLISHED, admin);
        seedTest("Algebra", "Official withdrawn", Test.TestType.OFFICIAL, Test.Status.WITHDRAWN, admin);
        seedTest("Algebra", "Custom draft", Test.TestType.CUSTOM, Test.Status.DRAFT, student);
        seedTest("Algebra", "Custom published", Test.TestType.CUSTOM, Test.Status.PUBLISHED, student);
        seedTest("Algebra", "Custom withdrawn", Test.TestType.CUSTOM, Test.Status.WITHDRAWN, student);
        seedTest("Physics", "Other subject test", Test.TestType.CUSTOM, Test.Status.PUBLISHED, student);

        Test publishedTest = fixtureTests.get("Official published");
        TestAttempt submitted = new TestAttempt();
        submitted.setTest(publishedTest);
        submitted.setUser(student);
        submitted.setAttemptNumber(1);
        submitted.setStartedAt(Instant.now().minusSeconds(120));
        submitted.setSubmittedAt(Instant.now().minusSeconds(60));
        submitted.setStatus(TestAttempt.Status.SUBMITTED);
        fixtureAttempts.add(attempts.save(submitted).getId());

        TestAttempt inProgress = new TestAttempt();
        inProgress.setTest(publishedTest);
        inProgress.setUser(student);
        inProgress.setAttemptNumber(2);
        inProgress.setStartedAt(Instant.now());
        fixtureAttempts.add(attempts.save(inProgress).getId());
    }

    @After("@us-adm-07")
    public void removeFixtures() {
        attempts.deleteAllById(fixtureAttempts);
        tests.deleteAllById(fixtureTests.values().stream().map(Test::getId).toList());
        if (student != null) {
            users.deleteById(student.getId());
        }
        subjects.deleteAllById(fixtureSubjects.values().stream().map(Subject::getId).toList());
    }

    @When("I request administrative tests for {string} with type {string} and status {string}")
    public void requestTests(String subject, String type, String status) throws Exception {
        MockHttpServletRequestBuilder request = get("/tests/search/adminBySubject")
                .queryParam("subject", fixtureSubjects.get(subject).getUri())
                .accept(MediaType.parseMediaType("application/hal+json"))
                .with(AuthenticationStepDefs.authenticate());
        if (!type.isEmpty()) {
            request.queryParam("type", type);
        }
        if (!status.isEmpty()) {
            request.queryParam("status", status);
        }
        steps.result = steps.mockMvc.perform(request);
    }

    @Then("the administrative test list contains exactly {string}")
    public void assertTestList(String expectedTitles) throws Exception {
        List<String> expected = expectedTitles.isEmpty() ? List.of() : List.of(expectedTitles.split(","));
        JsonNode body = responseBody();
        List<String> actual = new ArrayList<>();
        for (JsonNode row : body.path("_embedded").path("tests")) {
            actual.add(row.path("title").asString());
        }
        assertThat(actual).containsExactlyInAnyOrderElementsOf(expected);
        assertThat(body.at("/page/totalElements").asInt(-1)).isEqualTo(expected.size());
    }

    @Then("the administrative row for {string} has type {string}, status {string}, author {string} and {int} attempts")
    public void assertTestRow(String title, String type, String status, String author, int attemptCount)
            throws Exception {
        for (JsonNode row : responseBody().path("_embedded").path("tests")) {
            if (title.equals(row.path("title").asString())) {
                Test test = fixtureTests.get(title);
                assertThat(row.path("id").asLong(-1)).isEqualTo(test.getId());
                assertThat(row.path("testType").asString()).isEqualTo(type);
                assertThat(row.path("status").asString()).isEqualTo(status);
                assertThat(row.path("authorName").asString()).isEqualTo(author);
                assertThat(row.path("attemptCount").asInt(-1)).isEqualTo(attemptCount);
                assertThat(row.at("/_links/self/href").asString()).endsWith(test.getUri());
                return;
            }
        }
        throw new AssertionError("Missing test row for " + title);
    }

    private void seedTest(String subject, String title, Test.TestType type, Test.Status status, User author) {
        Test test = new Test();
        test.setTitle(title);
        test.setSubject(fixtureSubjects.get(subject));
        test.setTestType(type);
        test.setStatus(status);
        test.setAuthor(author);
        if (status != Test.Status.DRAFT) {
            test.setPublishedAt(Instant.now());
        }
        fixtureTests.put(title, tests.save(test));
    }

    private JsonNode responseBody() throws Exception {
        return steps.mapper.readTree(steps.result.andReturn().getResponse().getContentAsString());
    }
}
