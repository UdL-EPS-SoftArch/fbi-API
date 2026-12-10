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
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.equalTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

public class ViewGeneralStatisticsStepDefs {
    private static final String STATISTICS = "/testAttempts/search/generalStatistics";

    private final StepDefs steps;
    private final UserRepository users;
    private final SubjectRepository subjects;
    private final TestRepository tests;
    private final TestAttemptRepository attempts;
    private final JdbcTemplate jdbc;
    private final String fixturePrefix = "stats-" + UUID.randomUUID();
    private final Map<String, User> accounts = new HashMap<>();
    private final Map<String, Test> exams = new HashMap<>();
    private final List<Long> attemptIds = new ArrayList<>();
    private Long subjectId;
    private String requestedFrom;
    private String requestedTo;

    public ViewGeneralStatisticsStepDefs(StepDefs steps, UserRepository users, SubjectRepository subjects,
                                         TestRepository tests, TestAttemptRepository attempts, JdbcTemplate jdbc) {
        this.steps = steps;
        this.users = users;
        this.subjects = subjects;
        this.tests = tests;
        this.attempts = attempts;
        this.jdbc = jdbc;
    }

    @Given("these accounts were registered for general statistics")
    public void seedAccounts(DataTable table) {
        String encodedPassword = User.passwordEncoder.encode("password");
        for (Map<String, String> row : table.asMaps()) {
            String account = row.get("account");
            User user = new User();
            user.setUsername(fixturePrefix + "-" + account);
            user.setEmail(user.getUsername() + "@example.test");
            user.setPassword(encodedPassword);
            user.setRole(User.Role.valueOf(row.get("role")));
            User saved = users.save(user);
            accounts.put(account, saved);

            // JPA auditing sets createdAt on insert. Backdate the stored fixture after that insert.
            jdbc.update("UPDATE demo_user SET created_at = ? WHERE id = ?",
                    OffsetDateTime.parse(row.get("createdAt")), saved.getId());
        }
    }

    @Given("these tests exist for general statistics")
    public void seedTests(DataTable table) {
        Subject subject = new Subject();
        subject.setName(fixturePrefix);
        Subject savedSubject = subjects.save(subject);
        subjectId = savedSubject.getId();

        for (Map<String, String> row : table.asMaps()) {
            Test test = new Test();
            test.setTitle(row.get("test"));
            test.setSubject(savedSubject);
            test.setAuthor(accounts.get(row.get("author")));
            test.setTestType(Test.TestType.valueOf(row.get("type")));
            test.setStatus(Test.Status.valueOf(row.get("status")));
            test.setIsPublic(Boolean.parseBoolean(row.get("public")));
            String publishedAt = row.get("publishedAt");
            if (publishedAt != null) {
                test.setPublishedAt(Instant.parse(publishedAt));
            }
            exams.put(row.get("test"), tests.save(test));
        }
    }

    @Given("these attempts exist for general statistics")
    public void seedAttempts(DataTable table) {
        for (Map<String, String> row : table.asMaps()) {
            TestAttempt attempt = new TestAttempt();
            attempt.setTest(exams.get(row.get("test")));
            attempt.setUser(accounts.get(row.get("account")));
            attempt.setAttemptType(TestAttempt.AttemptType.valueOf(row.get("type")));
            attempt.setStatus(TestAttempt.Status.valueOf(row.get("status")));
            attempt.setStartedAt(Instant.parse(row.get("startedAt")));
            if (attempt.getStatus() == TestAttempt.Status.SUBMITTED) {
                attempt.setSubmittedAt(attempt.getStartedAt().plusSeconds(60));
            }
            attemptIds.add(attempts.save(attempt).getId());
        }
    }

    @When("I request general statistics from {string} to {string}")
    public void requestStatistics(String from, String to) throws Exception {
        requestedFrom = from;
        requestedTo = to;
        var request = get(STATISTICS).accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate());
        if (!from.isEmpty()) {
            request.queryParam("from", from);
        }
        if (!to.isEmpty()) {
            request.queryParam("to", to);
        }
        steps.result = steps.mockMvc.perform(request);
    }

    @Then("general statistics show {int} for registrations, {int} for active in 7 days, {int} for active in 30 days, "
            + "{int} for published official tests and {int} for published custom tests")
    public void verifyStatistics(int registrations, int activeLast7Days, int activeLast30Days,
                                 int publishedOfficial, int publishedCustom) throws Exception {
        steps.result.andExpect(jsonPath("$.registeredStudents", equalTo(registrations)))
                .andExpect(jsonPath("$.activeStudentsLast7Days", equalTo(activeLast7Days)))
                .andExpect(jsonPath("$.activeStudentsLast30Days", equalTo(activeLast30Days)))
                .andExpect(jsonPath("$.publishedTests.official", equalTo(publishedOfficial)))
                .andExpect(jsonPath("$.publishedTests.custom", equalTo(publishedCustom)));
    }

    @Then("the only days with attempts in general statistics are")
    public void verifyDaysWithAttempts(DataTable table) throws Exception {
        Map<LocalDate, Integer> counts = new HashMap<>();
        for (Map<String, String> row : table.asMaps()) {
            counts.put(LocalDate.parse(row.get("date")), Integer.parseInt(row.get("count")));
        }
        verifyDailySeries(counts);
    }

    @Then("every day has zero attempts in general statistics")
    public void verifyZeroAttempts() throws Exception {
        verifyDailySeries(Map.of());
    }

    private void verifyDailySeries(Map<LocalDate, Integer> counts) throws Exception {
        LocalDate firstDay = LocalDate.parse(requestedFrom);
        LocalDate lastDay = LocalDate.parse(requestedTo);
        int days = Math.toIntExact(ChronoUnit.DAYS.between(firstDay, lastDay) + 1);
        steps.result.andExpect(jsonPath("$.attemptsPerDay.length()", equalTo(days)));
        for (int index = 0; index < days; index++) {
            LocalDate day = firstDay.plusDays(index);
            String item = "$.attemptsPerDay[" + index + "]";
            steps.result.andExpect(jsonPath(item + ".date", equalTo(day.toString())))
                    .andExpect(jsonPath(item + ".count", equalTo(counts.getOrDefault(day, 0))));
        }
    }

    @After("@us-adm-22")
    public void deleteFixtures() {
        attempts.deleteAllById(attemptIds);
        tests.deleteAllById(exams.values().stream().map(Test::getId).toList());
        if (subjectId != null) {
            subjects.deleteById(subjectId);
        }
        users.deleteAllById(accounts.values().stream().map(User::getId).toList());
    }
}
