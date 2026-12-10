package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.SubjectRepository;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

public class ViewStudentParticipationStepDefs {
    private static final String PARTICIPATION = "/testAttempts/search/studentParticipation";

    private final StepDefs steps;
    private final SubjectRepository subjects;
    private final TestRepository tests;
    private final TestAttemptRepository attempts;
    private final UserRepository users;
    private final String fixturePrefix = "participation-" + UUID.randomUUID();
    private final Map<String, Subject> fixtureSubjects = new HashMap<>();
    private final Map<String, Test> fixtureTests = new HashMap<>();
    private final Map<String, User> fixtureStudents = new HashMap<>();
    private final List<Long> fixtureAttemptIds = new ArrayList<>();
    private boolean subjectFiltered;

    public ViewStudentParticipationStepDefs(StepDefs steps, SubjectRepository subjects, TestRepository tests,
                                             TestAttemptRepository attempts, UserRepository users) {
        this.steps = steps;
        this.subjects = subjects;
        this.tests = tests;
        this.attempts = attempts;
        this.users = users;
    }

    @Given("these tests exist for student participation")
    public void seedTests(DataTable table) {
        User administrator = users.findByUsername("admin").orElseThrow();
        for (Map<String, String> row : table.asMaps()) {
            Test test = new Test();
            test.setTitle(row.get("test"));
            test.setSubject(fixtureSubjects.computeIfAbsent(row.get("subject"), this::saveSubject));
            test.setTestType(Test.TestType.valueOf(row.get("type")));
            test.setAuthor(test.getTestType() == Test.TestType.OFFICIAL ? administrator : student("first"));
            test.setStatus(Test.Status.valueOf(row.get("status")));
            test.setIsPublic(Boolean.parseBoolean(row.get("public")));
            if (test.getStatus() != Test.Status.DRAFT) {
                test.setPublishedAt(Instant.parse("2000-01-01T00:00:00Z"));
            }
            fixtureTests.put(test.getTitle(), tests.save(test));
        }
    }

    @Given("these attempts exist for student participation")
    public void seedAttempts(DataTable table) {
        User administrator = users.findByUsername("admin").orElseThrow();
        for (Map<String, String> row : table.asMaps()) {
            TestAttempt attempt = new TestAttempt();
            attempt.setTest(fixtureTests.get(row.get("test")));
            String account = row.get("account");
            attempt.setUser(account.equals("admin") ? administrator : student(account));
            attempt.setAttemptType(TestAttempt.AttemptType.valueOf(row.get("type")));
            attempt.setStatus(TestAttempt.Status.valueOf(row.get("status")));
            attempt.setStartedAt(Instant.parse(row.get("startedAt")));
            if (attempt.getStatus() == TestAttempt.Status.SUBMITTED) {
                attempt.setSubmittedAt(attempt.getStartedAt().plusSeconds(60));
            }
            fixtureAttemptIds.add(attempts.save(attempt).getId());
        }
    }

    @When("I request student participation")
    public void requestParticipation() throws Exception {
        requestParticipation(Map.of());
    }

    @When("I request student participation with these parameters")
    public void requestFilteredParticipation(DataTable table) throws Exception {
        requestParticipation(table.asMap(String.class, String.class));
    }

    @Then("the student participation rows are")
    public void verifyRows(DataTable table) throws Exception {
        List<ParticipationRow> expected = table.asMaps().stream().map(row -> {
            Test test = fixtureTests.get(row.get("test"));
            return new ParticipationRow(test.getId(), test.getTitle(), Long.parseLong(row.get("attempts")),
                    Long.parseLong(row.get("uniqueStudents")));
        }).toList();
        assertEquals(expected, participationRows());
    }

    @Then("the student participation order is {string}")
    public void verifyOrder(String ranking) throws Exception {
        List<Long> expected = List.of(ranking.split(", ")).stream()
                .map(title -> fixtureTests.get(title).getId()).toList();
        assertEquals(expected, participationRows().stream().map(ParticipationRow::testId).toList());
    }

    @After("@us-adm-23")
    public void deleteFixtures() {
        attempts.deleteAllById(fixtureAttemptIds);
        tests.deleteAllById(fixtureTests.values().stream().map(Test::getId).toList());
        subjects.deleteAllById(fixtureSubjects.values().stream().map(Subject::getId).toList());
        users.deleteAllById(fixtureStudents.values().stream().map(User::getId).toList());
    }

    private Subject saveSubject(String name) {
        Subject subject = new Subject();
        subject.setName(fixturePrefix + " " + name);
        return subjects.save(subject);
    }

    private User student(String alias) {
        return fixtureStudents.computeIfAbsent(alias, name -> {
            User student = new User();
            student.setUsername(fixturePrefix + "-" + name);
            student.setEmail(student.getUsername() + "@example.test");
            student.setPassword(User.passwordEncoder.encode("password"));
            student.setRole(User.Role.STUDENT);
            return users.save(student);
        });
    }

    private void requestParticipation(Map<String, String> parameters) throws Exception {
        var request = get(PARTICIPATION).accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate());
        subjectFiltered = parameters.containsKey("subject");
        parameters.forEach((name, value) -> request.queryParam(name,
                name.equals("subject") ? "http://localhost" + fixtureSubjects.get(value).getUri() : value));
        steps.result = steps.mockMvc.perform(request);
    }

    private List<ParticipationRow> participationRows() throws Exception {
        JsonNode response = steps.mapper.readTree(steps.result.andReturn().getResponse().getContentAsString());
        JsonNode entries = response.required("tests");
        assertTrue(entries.isArray(), "Expected tests to be an array");
        Set<Long> fixtureTestIds = fixtureTests.values().stream().map(Test::getId).collect(Collectors.toSet());
        List<ParticipationRow> rows = new ArrayList<>();
        for (JsonNode entry : entries) {
            long testId = integerField(entry, "testId");
            // Unscoped requests can include tests from the shared application data.
            if (subjectFiltered || fixtureTestIds.contains(testId)) {
                rows.add(new ParticipationRow(testId, entry.required("title").asString(),
                        integerField(entry, "attempts"), integerField(entry, "uniqueStudents")));
            }
        }
        return rows;
    }

    private long integerField(JsonNode entry, String field) {
        JsonNode value = entry.required(field);
        assertTrue(value.isIntegralNumber(), "Expected " + field + " to be an integer");
        return value.longValue();
    }

    private record ParticipationRow(long testId, String title, long attempts, long uniqueStudents) {
    }
}
