package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.domain.Badge;
import cat.udl.eps.softarch.demo.domain.Leaderboard;
import cat.udl.eps.softarch.demo.domain.Question;
import cat.udl.eps.softarch.demo.domain.Report;
import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.UriEntity;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.domain.UserBadge;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.repository.BadgeRepository;
import cat.udl.eps.softarch.demo.repository.LeaderboardRepository;
import cat.udl.eps.softarch.demo.repository.NotificationRepository;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
import cat.udl.eps.softarch.demo.repository.ReportRepository;
import cat.udl.eps.softarch.demo.repository.SubjectRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserBadgeRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import org.springframework.data.repository.CrudRepository;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class AdministrativeAccessStepDefs {
    private static final String PASSWORD = "password";
    private static final String REVOCABLE_ADMIN = "adm02-session-admin";

    private final StepDefs steps;
    private final UserRepository users;
    private final SubjectRepository subjects;
    private final BadgeRepository badges;
    private final LeaderboardRepository leaderboards;
    private final NotificationRepository notifications;
    private final ReportRepository reports;
    private final UserBadgeRepository userBadges;
    private final TestRepository tests;
    private final QuestionRepository questions;
    private final AnswerOptionRepository options;
    private final Deque<Runnable> cleanup = new ArrayDeque<>();

    private String fixture;
    private int visitorStatus;
    private int studentStatus;
    private int administratorStatus;
    private String sessionToken;
    private JsonNode studentAnswerKey;
    private JsonNode administratorAnswerKey;

    public AdministrativeAccessStepDefs(StepDefs steps, UserRepository users, SubjectRepository subjects,
                                        BadgeRepository badges, LeaderboardRepository leaderboards,
                                        NotificationRepository notifications, ReportRepository reports,
                                        UserBadgeRepository userBadges, TestRepository tests,
                                        QuestionRepository questions, AnswerOptionRepository options) {
        this.steps = steps;
        this.users = users;
        this.subjects = subjects;
        this.badges = badges;
        this.leaderboards = leaderboards;
        this.notifications = notifications;
        this.reports = reports;
        this.userBadges = userBadges;
        this.tests = tests;
        this.questions = questions;
        this.options = options;
    }

    @Given("the administrative access fixture {string}")
    public void selectFixture(String fixture) {
        this.fixture = fixture;
    }

    @When("a visitor, a student and an administrator each send {string} to {string} with body {string}")
    public void sendAsEachRole(String method, String path, String body) throws Exception {
        visitorStatus = sendWithFreshFixture(method, path, body, request -> request);
        studentStatus = sendWithFreshFixture(method, path, body, httpBasic("demo", PASSWORD));
        administratorStatus = sendWithFreshFixture(method, path, body, httpBasic("admin", PASSWORD));
    }

    @Then("the visitor receives 401, the student receives 403 and the administrator receives {int}")
    public void verifyRoleDecisions(int success) {
        assertAll(
                () -> assertEquals(401, visitorStatus, "Visitor"),
                () -> assertEquals(403, studentStatus, "Student"),
                () -> assertEquals(success, administratorStatus, "Administrator"));
    }

    @When("the student and the administrator each request the official answer key")
    public void requestAnswerKeys() throws Exception {
        String optionUri = createItem();
        studentAnswerKey = readAnswerKey(optionUri, "demo");
        administratorAnswerKey = readAnswerKey(optionUri, "admin");
    }

    @Then("only the administrator can see which option is correct")
    public void verifyAnswerKeyVisibility() {
        JsonNode studentCorrectness = studentAnswerKey.path("isCorrect");
        assertTrue(studentCorrectness.isMissingNode() || studentCorrectness.isNull(),
                "The student's response discloses correctness");
        assertTrue(administratorAnswerKey.path("isCorrect").asBoolean(), "The administrator can see the correct option");
    }

    @Given("I have a Bearer session for a test administrator")
    public void openAdministratorSession() throws Exception {
        User administrator = new User();
        administrator.setUsername(REVOCABLE_ADMIN);
        administrator.setEmail(REVOCABLE_ADMIN + "@sample.app");
        administrator.setRole(User.Role.ADMIN);
        administrator.setPassword(PASSWORD);
        administrator.encodePassword();
        saveFixture(users, administrator);

        var response = steps.mockMvc.perform(post("/sessions")
                        .accept(MediaType.APPLICATION_JSON)
                        .with(httpBasic(REVOCABLE_ADMIN, PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn().getResponse();
        sessionToken = steps.mapper.readTree(response.getContentAsString()).path("token").asString();
        assertFalse(sessionToken.isBlank(), "Session token");
    }

    @Given("the role of that administrator has been revoked")
    public void revokeAdministratorRole() {
        User administrator = user(REVOCABLE_ADMIN);
        administrator.setRole(User.Role.STUDENT);
        users.save(administrator);
    }

    @When("I use that session to create the subject {string}")
    public void createSubjectWithSession(String name) throws Exception {
        var request = post("/subjects")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + sessionToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(steps.mapper.writeValueAsString(Map.of("name", name)));
        perform(request, HttpMethod.POST, "/subjects");
    }

    @Then("the subject {string} does not exist")
    public void subjectDoesNotExist(String name) {
        assertFalse(subjects.existsByNameIgnoreCase(name), "Unexpected subject: " + name);
    }

    @After("@US-ADM-02")
    public void removeFixtures() {
        while (!cleanup.isEmpty()) {
            cleanup.pop().run();
        }
    }

    private int sendWithFreshFixture(String verb, String path, String body, RequestPostProcessor authentication)
            throws Exception {
        // A successful write by one role must not change the setup for the next role.
        try {
            String item = createItem();
            String resolvedPath = path.replace("{item}", item);
            HttpMethod method = HttpMethod.valueOf(verb);
            var request = request(method, resolvedPath).with(authentication);
            if (!body.isEmpty()) {
                request.contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace("{item}", item).replace("{student}", user("demo").getUri()));
            }
            return perform(request, method, resolvedPath).getStatus();
        } finally {
            removeFixtures();
        }
    }

    private MockHttpServletResponse perform(MockHttpServletRequestBuilder request, HttpMethod method, String path)
            throws Exception {
        if (!method.equals(HttpMethod.DELETE)) {
            request.accept(MediaType.APPLICATION_JSON);
        }
        steps.result = steps.mockMvc.perform(request);
        var response = steps.result.andReturn().getResponse();
        if (method.equals(HttpMethod.POST) && response.getStatus() == 201) {
            switch (path) {
                case "/subjects" -> removeCreatedResource(subjects, response);
                case "/badges" -> removeCreatedResource(badges, response);
                case "/notifications" -> removeCreatedResource(notifications, response);
                case "/tests" -> removeCreatedResource(tests, response);
                case "/answerOptions" -> removeCreatedResource(options, response);
                case "/test-validations" -> { /* Validation updates the existing draft. */ }
                case "/test-previews" -> { /* Grading previews are not persisted. */ }
                default -> throw new IllegalArgumentException("Unexpected creation path: " + path);
            }
        }
        return response;
    }

    private JsonNode readAnswerKey(String optionUri, String username) throws Exception {
        var response = steps.mockMvc.perform(get(optionUri)
                        .queryParam("projection", "answerKey")
                        .accept(MediaType.APPLICATION_JSON)
                        .with(httpBasic(username, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.optionText").value("US-ADM-02 correct answer"))
                .andReturn().getResponse();
        return steps.mapper.readTree(response.getContentAsString());
    }

    private void removeCreatedResource(CrudRepository<?, Long> repository, MockHttpServletResponse response) {
        String location = response.getHeader(HttpHeaders.LOCATION);
        assertNotNull(location, "Created resource location");
        String path = URI.create(location).getPath();
        Long id = Long.valueOf(path.substring(path.lastIndexOf('/') + 1));
        cleanup.push(() -> repository.deleteById(id));
    }

    private String createItem() {
        return switch (fixture) {
            case "none" -> "";
            case "subject" -> subject().getUri();
            case "badge" -> badge().getUri();
            case "leaderboard entry" -> leaderboard().getUri();
            case "student's report" -> report("demo").getUri();
            case "another user's report" -> report("admin").getUri();
            case "student's awarded badge" -> awardedBadge().getUri();
            case "official draft" -> officialDraft("admin").getUri();
            case "former admin's draft" -> officialDraft("demo").getUri();
            case "official question" -> officialQuestion("demo").getUri();
            case "another user's official question" -> officialQuestion("admin").getUri();
            case "official answer option" -> officialAnswerOption().getUri();
            default -> throw new IllegalArgumentException("Unknown administrative access fixture: " + fixture);
        };
    }

    private Subject subject() {
        Subject subject = new Subject();
        subject.setName("US-ADM-02 existing subject");
        return saveFixture(subjects, subject);
    }

    private Badge badge() {
        Badge badge = new Badge();
        badge.setName("US-ADM-02 existing badge");
        badge.setRequirementType("OFFICIAL_TESTS_COMPLETED");
        badge.setRequirementValue(1);
        return saveFixture(badges, badge);
    }

    private Leaderboard leaderboard() {
        Leaderboard entry = new Leaderboard();
        entry.setUser(user("demo"));
        entry.setLeaderboardType(Leaderboard.LeaderboardType.SUBJECT);
        entry.setSubject(subject());
        entry.setScore(10);
        entry.setRank(1);
        entry.setCalculatedAt(Instant.now());
        return saveFixture(leaderboards, entry);
    }

    private Report report(String reporter) {
        Report report = new Report();
        report.setReporter(user(reporter));
        report.setReason("US-ADM-02 pending report");
        return saveFixture(reports, report);
    }

    private UserBadge awardedBadge() {
        UserBadge award = new UserBadge();
        award.setBadge(badge());
        award.setUser(user("demo"));
        award.setEarnedAt(Instant.now());
        return saveFixture(userBadges, award);
    }

    private Test officialDraft(String author) {
        Test test = new Test();
        test.setAuthor(user(author));
        test.setSubject(subject());
        test.setTitle("US-ADM-02 existing official draft");
        test.setTestType(Test.TestType.OFFICIAL);
        test.setYear(2025);
        return saveFixture(tests, test);
    }

    private Question officialQuestion(String author) {
        Question question = new Question();
        question.setTest(officialDraft(author));
        question.setQuestionText("US-ADM-02 official question");
        question.setOrderIndex(0);
        return saveFixture(questions, question);
    }

    private AnswerOption officialAnswerOption() {
        AnswerOption option = new AnswerOption();
        option.setQuestion(officialQuestion("demo"));
        option.setOptionText("US-ADM-02 correct answer");
        option.setIsCorrect(true);
        option.setOrderIndex(0);
        return saveFixture(options, option);
    }

    private User user(String username) {
        return users.findByUsername(username).orElseThrow();
    }

    private <T extends UriEntity<Long>> T saveFixture(CrudRepository<T, Long> repository, T entity) {
        T saved = repository.save(entity);
        cleanup.push(() -> repository.deleteById(saved.getId()));
        return saved;
    }
}
