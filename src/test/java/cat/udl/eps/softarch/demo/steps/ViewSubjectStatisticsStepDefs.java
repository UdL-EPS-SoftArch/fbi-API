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

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

public class ViewSubjectStatisticsStepDefs {
    private static final String STATISTICS = "/testAttempts/search/subjectStatistics";

    private final StepDefs steps;
    private final SubjectRepository subjects;
    private final TestRepository tests;
    private final TestAttemptRepository attempts;
    private final UserRepository users;
    private final String fixturePrefix = "subject-stats-" + UUID.randomUUID();
    private final Map<String, Subject> fixtureSubjects = new HashMap<>();
    private final Map<String, Test> fixtureTests = new HashMap<>();
    private final Map<String, User> fixtureStudents = new HashMap<>();
    private final List<Long> fixtureAttemptIds = new ArrayList<>();

    public ViewSubjectStatisticsStepDefs(StepDefs steps, SubjectRepository subjects, TestRepository tests,
                                         TestAttemptRepository attempts, UserRepository users) {
        this.steps = steps;
        this.subjects = subjects;
        this.tests = tests;
        this.attempts = attempts;
        this.users = users;
    }

    @Given("there is a subject named {string} for subject statistics")
    public void seedSubject(String name) {
        fixtureSubjects.computeIfAbsent(name, this::saveSubject);
    }

    @Given("these tests exist for subject statistics")
    public void seedTests(DataTable table) {
        User administrator = users.findByUsername("admin").orElseThrow();
        for (Map<String, String> row : table.asMaps()) {
            Test test = new Test();
            test.setTitle(row.get("test"));
            test.setSubject(fixtureSubjects.computeIfAbsent(row.get("subject"), this::saveSubject));
            test.setTestType(Test.TestType.valueOf(row.get("type")));
            test.setStatus(Test.Status.valueOf(row.get("status")));
            boolean official = test.getTestType() == Test.TestType.OFFICIAL;
            test.setAuthor(official ? administrator : student("second"));
            test.setIsPublic(official && test.getStatus() == Test.Status.PUBLISHED);
            if (row.get("publishedAt") != null) {
                test.setPublishedAt(Instant.parse(row.get("publishedAt")));
            }
            fixtureTests.put(test.getTitle(), tests.save(test));
        }
    }

    @Given("these attempts exist for subject statistics")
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
            if (row.get("score") != null) {
                attempt.setScore(Integer.valueOf(row.get("score")));
            }
            fixtureAttemptIds.add(attempts.save(attempt).getId());
        }
    }

    @When("I request subject statistics for {string} from {string} to {string}")
    public void requestStatistics(String subject, String from, String to) throws Exception {
        var request = get(STATISTICS).accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate());
        if (!subject.isEmpty()) {
            request.queryParam("subject", "http://localhost" + fixtureSubjects.get(subject).getUri());
        }
        if (!from.isEmpty()) {
            request.queryParam("from", from);
        }
        if (!to.isEmpty()) {
            request.queryParam("to", to);
        }
        steps.result = steps.mockMvc.perform(request);
    }

    @Then("the subject statistics counts are {int} for tests, {int} for attempts and {int} for participating students")
    public void verifyCounts(int testCount, int attemptCount, int participatingStudents) throws Exception {
        steps.result.andExpect(jsonPath("$.testCount").value(testCount))
                .andExpect(jsonPath("$.attemptCount").value(attemptCount))
                .andExpect(jsonPath("$.participatingStudents").value(participatingStudents));
    }

    @Then("the subject average score is {double}")
    public void verifyAverage(double averageScore) throws Exception {
        steps.result.andExpect(jsonPath("$.averageScore").isNumber())
                .andExpect(jsonPath("$.averageScore").value(equalTo(averageScore), Double.class));
    }

    @Then("the subject average score is null")
    public void verifyMissingAverage() throws Exception {
        steps.result.andExpect(jsonPath("$.averageScore").value(nullValue()));
    }

    @Then("the official score distribution is")
    public void verifyDistribution(DataTable table) throws Exception {
        List<Map<String, String>> rows = table.asMaps();
        steps.result.andExpect(jsonPath("$.officialScoreDistribution").isArray())
                .andExpect(jsonPath("$.officialScoreDistribution.length()").value(rows.size()));
        for (int index = 0; index < rows.size(); index++) {
            Map<String, String> row = rows.get(index);
            String entry = "$.officialScoreDistribution[" + index + "]";
            steps.result.andExpect(jsonPath(entry + ".score").value(Integer.parseInt(row.get("score"))))
                    .andExpect(jsonPath(entry + ".count").value(Integer.parseInt(row.get("count"))));
        }
    }

    @Then("the official score distribution is empty")
    public void verifyEmptyDistribution() throws Exception {
        steps.result.andExpect(jsonPath("$.officialScoreDistribution").isArray())
                .andExpect(jsonPath("$.officialScoreDistribution").isEmpty());
    }

    @After("@us-adm-24")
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
}
