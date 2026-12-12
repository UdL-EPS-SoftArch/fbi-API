package cat.udl.eps.softarch.demo.steps;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import cat.udl.eps.softarch.demo.domain.Badge;
import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.domain.UserBadge;
import cat.udl.eps.softarch.demo.repository.BadgeRepository;
import cat.udl.eps.softarch.demo.repository.SubjectRepository;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserBadgeRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;

public class ViewBadgeProgressStepDefs {
    private static final String PASSWORD = "badge-progress-password";
    private static final Instant STARTED_AT = Instant.parse("2025-01-01T10:00:00Z");
    private static final Instant SUBMITTED_AT = STARTED_AT.plusSeconds(60);

    private final StepDefs steps;
    private final AuthenticationStepDefs authentication;
    private final UserRepository users;
    private final SubjectRepository subjects;
    private final TestRepository tests;
    private final TestAttemptRepository attempts;
    private final BadgeRepository badges;
    private final UserBadgeRepository userBadges;
    private final Map<String, User> students = new HashMap<>();
    private final Map<String, Badge> badgeFixtures = new HashMap<>();
    private final Map<String, Test> testFixtures = new HashMap<>();
    private final List<Long> attemptIds = new ArrayList<>();
    private final List<Long> userBadgeIds = new ArrayList<>();
    private Subject subject;

    public ViewBadgeProgressStepDefs(StepDefs steps, AuthenticationStepDefs authentication,
                                    UserRepository users, SubjectRepository subjects, TestRepository tests,
                                    TestAttemptRepository attempts, BadgeRepository badges,
                                    UserBadgeRepository userBadges) {
        this.steps = steps;
        this.authentication = authentication;
        this.users = users;
        this.subjects = subjects;
        this.tests = tests;
        this.attempts = attempts;
        this.badges = badges;
        this.userBadges = userBadges;
    }

    @Given("the badge progress students exist")
    public void createStudents() {
        for (String student : List.of("first", "second")) {
            User user = new User();
            user.setUsername("badge-progress-" + UUID.randomUUID());
            user.setEmail(user.getUsername() + "@sample.app");
            user.setPassword(PASSWORD);
            user.encodePassword();
            students.put(student, users.save(user));
        }
    }

    @Given("these badge requirements exist")
    public void createBadges(DataTable table) {
        for (Map<String, String> row : table.asMaps()) {
            Badge badge = new Badge();
            badge.setName(row.get("name"));
            badge.setIconUrl("/icons/" + badge.getName().replace(' ', '-') + ".png");
            badge.setRequirementType(row.get("requirementType"));
            badge.setRequirementValue(Integer.valueOf(row.get("requirementValue")));
            badge.setIsActive(Boolean.valueOf(row.get("active")));
            badgeFixtures.put(badge.getName(), badges.save(badge));
        }
    }

    @Given("these attempts are recorded for badge progress")
    public void createAttempts(DataTable table) {
        subject = new Subject();
        subject.setName("Badge progress subject");
        subject = subjects.save(subject);
        for (Map<String, String> row : table.asMaps()) {
            Test test = testFixtures.computeIfAbsent(row.get("test"), title -> createTest(title, row.get("testType")));
            TestAttempt attempt = new TestAttempt();
            attempt.setTest(test);
            attempt.setUser(students.get(row.get("student")));
            attempt.setAttemptType(TestAttempt.AttemptType.valueOf(row.get("attemptType")));
            attempt.setStatus(TestAttempt.Status.valueOf(row.get("status")));
            attempt.setStartedAt(STARTED_AT);
            if (attempt.getStatus() == TestAttempt.Status.SUBMITTED) {
                attempt.setSubmittedAt(SUBMITTED_AT);
                attempt.setScore(Integer.valueOf(row.get("score")));
                attempt.setCorrectCount(Integer.valueOf(row.get("correct")));
                attempt.setIncorrectCount(Integer.valueOf(row.get("incorrect")));
                attempt.setUnansweredCount(Integer.valueOf(row.get("unanswered")));
            }
            // Seed attempt history directly so the repository event does not award badges during setup.
            attemptIds.add(attempts.save(attempt).getId());
        }
    }

    private Test createTest(String title, String type) {
        Test test = new Test();
        test.setTitle(title);
        test.setSubject(subject);
        test.setTestType(Test.TestType.valueOf(type));
        test.setStatus(Test.Status.PUBLISHED);
        test.setIsPublic(true);
        test.setPublishedAt(STARTED_AT.minusSeconds(60));
        return tests.save(test);
    }

    @Given("the {string} badge progress student earned {string} and hid it on their public profile")
    public void createEarnedBadge(String student, String name) {
        UserBadge award = new UserBadge();
        award.setUser(students.get(student));
        award.setBadge(badgeFixtures.get(name));
        award.setEarnedAt(SUBMITTED_AT);
        award.setIsVisible(false);
        userBadgeIds.add(userBadges.save(award).getId());
    }

    @When("the {string} badge progress student opens their badge progress")
    public void studentOpensBadgeProgress(String student) throws Exception {
        authentication.iLoginAsWithPassword(students.get(student).getUsername(), PASSWORD);
        requestBadgeProgress();
    }

    @When("I request my badge progress")
    public void requestBadgeProgress() throws Exception {
        steps.result = steps.mockMvc.perform(get("/badges/search/myProgress")
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @Then("the pending badges include these requirements and progress values")
    public void pendingBadgesMatch(DataTable table) throws Exception {
        for (Map<String, String> row : table.asMaps()) {
            String name = row.get("name");
            String path = assertListedBadge(name, false);
            steps.result.andExpect(jsonPath(path + ".requirementType", contains(row.get("requirementType"))))
                    .andExpect(jsonPath(path + ".requirementValue", contains(Integer.valueOf(row.get("requirementValue")))))
                    .andExpect(jsonPath(path + ".progress", contains(Integer.valueOf(row.get("progress")))));
        }
    }

    @Then("the badge progress marks {string} as earned")
    public void earnedBadgeIsListed(String name) throws Exception {
        Badge badge = badgeFixtures.get(name);
        String path = assertListedBadge(name, true);
        steps.result.andExpect(jsonPath(path + ".requirementType", contains(badge.getRequirementType())))
                .andExpect(jsonPath(path + ".requirementValue", contains(badge.getRequirementValue())));
    }

    @Then("the badge progress does not list {string}")
    public void badgeIsNotListed(String name) throws Exception {
        steps.result.andExpect(jsonPath(badgePath(name), hasSize(0)));
    }

    private String assertListedBadge(String name, boolean earned) throws Exception {
        String path = badgePath(name);
        steps.result.andExpect(jsonPath(path, hasSize(1)))
                .andExpect(jsonPath(path + ".iconUrl", contains(badgeFixtures.get(name).getIconUrl())))
                .andExpect(jsonPath(path + ".earned", contains(earned)));
        return path;
    }

    private String badgePath(String name) {
        return "$._embedded.badges[?(@.name == '%s')]".formatted(name);
    }

    @After(value = "@US-EST-28 or @US-EST-49", order = 0)
    public void removeFixtures() {
        attempts.deleteAllById(attemptIds);
        userBadges.deleteAllById(userBadgeIds);
        tests.deleteAll(testFixtures.values());
        badges.deleteAll(badgeFixtures.values());
        if (subject != null && subject.getId() != null) {
            subjects.deleteById(subject.getId());
        }
        users.deleteAll(students.values());
    }
}
