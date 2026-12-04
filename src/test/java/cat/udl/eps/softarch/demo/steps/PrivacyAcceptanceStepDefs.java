package cat.udl.eps.softarch.demo.steps;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

import cat.udl.eps.softarch.demo.domain.AnswerAttempt;
import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.domain.AttemptQuestion;
import cat.udl.eps.softarch.demo.domain.Badge;
import cat.udl.eps.softarch.demo.domain.Leaderboard;
import cat.udl.eps.softarch.demo.domain.Question;
import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.domain.UserBadge;
import cat.udl.eps.softarch.demo.repository.AnswerAttemptRepository;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.repository.BadgeRepository;
import cat.udl.eps.softarch.demo.repository.LeaderboardRepository;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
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
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.function.Executable;
import org.springframework.hateoas.MediaTypes;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

@RequiredArgsConstructor
public class PrivacyAcceptanceStepDefs {
    private static final String STUDENT = "privacy-acceptance-student";
    private static final String NAME = "Privacy Acceptance Student";
    private static final String AVATAR = "https://example.org/privacy-acceptance.png";
    private static final String BIO = "Privacy acceptance profile biography";
    private static final LocalDate BIRTH_DATE = LocalDate.of(2002, 4, 17);
    private static final String TITLE = "Privacy acceptance exam";
    private static final String BADGE_NAME = "Privacy acceptance badge";
    private static final String QUESTION = "Privacy acceptance submitted question";
    private static final String OPTION = "Privacy acceptance selected answer";
    private static final int RESULT_SCORE = 7;

    private final StepDefs steps;
    private final AuthenticationStepDefs authentication;
    private final ConfigurePrivacySettingsStepDefs privacySettings;
    private final UserRepository users;
    private final SubjectRepository subjects;
    private final TestRepository tests;
    private final QuestionRepository questions;
    private final AnswerOptionRepository options;
    private final TestAttemptRepository attempts;
    private final AnswerAttemptRepository answers;
    private final BadgeRepository badges;
    private final UserBadgeRepository userBadges;
    private final LeaderboardRepository leaderboards;

    private final List<AttemptFixture> results = new ArrayList<>();
    private final List<Long> rankingIds = new ArrayList<>();
    private User student;
    private Subject subject;
    private Test exam;
    private Question question;
    private AnswerOption option;
    private Badge badge;
    private UserBadge earnedBadge;
    private String viewer;

    @Given("the privacy acceptance profile has identifiable personal data")
    public void seedProfile() {
        student = users.findByUsername(STUDENT).orElseThrow();
        student.setFullName(NAME);
        student.setProfilePicture(AVATAR);
        student.setBio(BIO);
        student.setBirthDate(BIRTH_DATE);
        student = users.save(student);
    }

    @Given("the privacy acceptance student authored a public exam")
    public void seedExam() {
        subject = new Subject();
        subject.setName("Privacy acceptance subject");
        subject = subjects.save(subject);

        exam = new Test();
        exam.setSubject(subject);
        exam.setAuthor(student);
        exam.setTitle(TITLE);
        exam.setStatus(Test.Status.PUBLISHED);
        exam.setIsPublic(true);
        exam.setPublishedAt(Instant.now());
        exam = tests.save(exam);
    }

    @Given("the privacy acceptance exam has attempts and answers from three accounts")
    public void seedAcademicRecords() {
        question = new Question();
        question.setTest(exam);
        question.setQuestionText(QUESTION);
        question.setScore(RESULT_SCORE);
        question = questions.save(question);

        option = new AnswerOption();
        option.setQuestion(question);
        option.setOptionText(OPTION);
        option.setIsCorrect(true);
        option = options.save(option);

        saveAttempt(student, TestAttempt.Status.SUBMITTED);
        saveAttempt(student, TestAttempt.Status.IN_PROGRESS);
        saveAttempt(users.findByUsername("demo").orElseThrow(), TestAttempt.Status.SUBMITTED);
        saveAttempt(users.findByUsername("admin").orElseThrow(), TestAttempt.Status.SUBMITTED);
    }

    @Given("the privacy acceptance student has an earned badge hidden by default")
    public void seedBadge() {
        badge = new Badge();
        badge.setName(BADGE_NAME);
        badge.setRequirementType("OFFICIAL_TESTS_COMPLETED");
        badge.setRequirementValue(1);
        badge = badges.save(badge);

        earnedBadge = new UserBadge();
        earnedBadge.setUser(student);
        earnedBadge.setBadge(badge);
        earnedBadge.setEarnedAt(Instant.now());
        earnedBadge.setIsVisible(false);
        earnedBadge = userBadges.save(earnedBadge);
    }

    @Given("the privacy acceptance student has global and subject rankings")
    public void seedRankings() {
        subject = new Subject();
        subject.setName("Privacy acceptance rankings");
        subject = subjects.save(subject);
        saveRanking(Leaderboard.LeaderboardType.GLOBAL, null, 83);
        saveRanking(Leaderboard.LeaderboardType.SUBJECT, subject, 47);
    }

    @Given("the privacy acceptance viewer is {string}")
    public void selectViewer(String account) {
        viewer = account;
        if ("visitor".equals(viewer)) {
            authentication.iMNotLoggedIn();
        } else {
            authentication.iLoginAsWithPassword("owner".equals(viewer) ? STUDENT : viewer, "password");
        }
    }

    @When("the owner changes the earned badge visibility to {word}")
    public void changeBadgeVisibility(String visible) throws Exception {
        steps.result = steps.mockMvc.perform(patch(earnedBadge.getUri())
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaTypes.HAL_JSON)
                .content(steps.mapper.writeValueAsString(Map.of("isVisible", Boolean.parseBoolean(visible))))
                .with(AuthenticationStepDefs.authenticate()));
    }

    @When("the owner sets the profile publication to {string}")
    public void setPublication(String publication) throws Exception {
        switch (publication) {
            case "defaults" -> { }
            case "name only" -> updatePreference("showFullName", true);
            case "email only" -> updatePreference("showEmail", true);
            case "revoked" -> {
                updatePreference("showFullName", true);
                updatePreference("showEmail", true);
                updatePreference("showFullName", false);
                updatePreference("showEmail", false);
            }
            case "private with both details opted in" -> {
                updatePreference("showFullName", true);
                updatePreference("showEmail", true);
                updatePreference("profilePublic", false);
            }
            default -> throw new IllegalArgumentException("Unknown profile publication: " + publication);
        }
    }

    @Then("the profile reads enforce these privacy settings")
    public void checkProfileReads(DataTable table) {
        assertAll("Profile responses for " + viewer, table.asMaps().stream().map(row -> (Executable) () -> {
            String route = row.get("route");
            MockHttpServletRequestBuilder request = profileRequest(route);
            int status = Integer.parseInt(row.get(viewer.equals("visitor") ? "visitor" : "signed-in"));
            JsonNode body = read(route, request, status);
            if (status != 200) {
                assertNoAcademicDetails(body);
                return;
            }

            JsonNode profile = findRecord(body, "users", "username", STUDENT);
            boolean privateProfileAccess = !route.equals("public profile")
                    && (viewer.equals("owner") || viewer.equals("admin"));
            boolean showName = privateProfileAccess || row.get("name").equals("shown");
            boolean showEmail = privateProfileAccess || row.get("email").equals("shown");
            boolean showAvatar = privateProfileAccess || row.get("avatar").equals("shown");
            List<Executable> fields = new ArrayList<>();
            fields.add(() -> checkField(profile, "fullName", showName ? NAME : null));
            fields.add(() -> checkField(profile, "email", showEmail ? student.getEmail() : null));
            fields.add(() -> checkField(profile, "profilePicture", showAvatar ? AVATAR : null));
            if (!privateProfileAccess) {
                for (String field : List.of("birthDate", "role", "showFullName", "showEmail", "authorities",
                        "emailVerified", "suspended")) {
                    fields.add(() -> checkField(profile, field, null));
                }
                if (!showAvatar) {
                    fields.add(() -> checkField(profile, "bio", null));
                }
            } else if (route.equals("user detail")) {
                fields.add(() -> assertTrue(profile.hasNonNull("birthDate"), "Account details include the date of birth"));
                fields.add(() -> checkField(profile, "bio", BIO));
            }
            fields.add(() -> assertNoSecrets(body));
            fields.add(() -> assertNoAcademicDetails(body));
            assertAll(route, fields);
        }));
    }

    @Then("the badge responses use visibility {word} on the public profile and obey authentication")
    public void checkBadgeReads(String visible) {
        boolean publicBadge = Boolean.parseBoolean(visible);
        boolean maySeeAward = publicBadge || viewer.equals("owner") || viewer.equals("admin");
        int listStatus = viewer.equals("visitor") ? 401 : 200;
        int detailStatus = viewer.equals("visitor") ? 401 : maySeeAward ? 200 : 404;
        assertAll("Earned badge responses for " + viewer,
                () -> {
                    JsonNode body = read("public profile", profileRequest("public profile"), 200);
                    assertEquals(publicBadge, body.path("badges").findValuesAsString("name").contains(BADGE_NAME),
                            "Public profile badge visibility");
                },
                () -> checkBadgeList("badge collection", get("/userBadges").param("size", "100"), listStatus, maySeeAward),
                () -> checkBadgeList("badge search", get("/userBadges/search/findByUser")
                        .param("user", student.getUri()).param("size", "100"), listStatus, maySeeAward),
                () -> {
                    JsonNode body = read("badge detail", get(earnedBadge.getUri()), detailStatus);
                    if (detailStatus == 200) {
                        assertTrue(containsUri(body, earnedBadge.getUri()), "Expected the earned badge");
                    }
                });
    }

    @Then("the public leaderboard responses preserve my position and score with display name {string}")
    public void checkLeaderboardReads(String displayName) {
        assertAll("Leaderboard responses for " + viewer,
                () -> checkRanking("subject leaderboard", get("/leaderboards/search/findBySubjectOrderByRankAsc")
                        .param("subject", subject.getUri()), 47, displayName),
                () -> checkRanking("global leaderboard", get("/leaderboards/search/findByLeaderboardTypeOrderByRankAsc")
                        .param("type", "GLOBAL").param("size", "100"), 83, displayName),
                () -> checkRanking("home leaderboard", get("/leaderboardSummary"), 83, displayName));
    }

    @Then("the targeted {word} attempt reads return these statuses")
    public void checkTargetedReads(String attemptState, DataTable table) {
        AttemptFixture fixture = attemptState.equals("admin-owned")
                ? resultFor("admin", TestAttempt.Status.SUBMITTED)
                : resultFor(STUDENT, TestAttempt.Status.valueOf(attemptState));
        String column = attemptState.equals("admin-owned") && viewer.equals("admin") ? "owner" : viewer;

        assertAll(attemptState + " attempt reads for " + viewer,
                table.asMaps().stream().map(row -> (Executable) () -> {
                    String route = row.get("route");
                    int expectedStatus = Integer.parseInt(row.get(column));
                    JsonNode body = read(route, attemptRequest(route, fixture), expectedStatus);
                    if (expectedStatus != 200) {
                        assertNoAcademicDetails(body);
                    } else if (route.equals("attempt")) {
                        assertEquals(fixture.attempt().getStatus().name(), body.path("status").asString());
                        if (fixture.attempt().getStatus() == TestAttempt.Status.SUBMITTED) {
                            assertEquals(RESULT_SCORE, body.path("score").asInt());
                        }
                    } else if (route.equals("review")) {
                        assertEquals(QUESTION, body.at("/questions/0/questionText").asString());
                        assertEquals(OPTION, body.at("/questions/0/selectedOption/text").asString());
                    } else if (List.of("answer", "answers by attempt", "absolute answer URI").contains(route)) {
                        assertTrue(containsUri(body, fixture.answer().getUri()), "Expected the requested answer");
                    } else if (route.equals("attempts by user") || route.equals("history")) {
                        boolean expected = !route.equals("history")
                                || fixture.attempt().getStatus() == TestAttempt.Status.SUBMITTED;
                        assertEquals(expected, containsUri(body, fixture.attempt().getUri()), route + " visibility");
                    }
                }));
    }

    @Then("each academic listing follows the viewer's access permissions for the exam")
    public void checkGeneralReads() {
        int status = viewer.equals("visitor") ? 401 : 200;
        assertAll("General academic records for " + viewer,
                () -> checkResultList("attempt collection", get("/testAttempts"), status, false, false),
                () -> checkResultList("attempts by test", get("/testAttempts/search/findByTest")
                        .param("test", exam.getUri()), status, false, false),
                () -> checkResultList("answer collection", get("/answerAttempts"), status, true, false),
                () -> checkResultList("personal history", get("/testAttempts/search/myHistory"), status, false, true));
    }

    @Then("these public responses preserve their public content without personal data or academic records")
    public void checkPublicReads(DataTable table) {
        assertAll("Public responses for " + viewer, table.asMaps().stream().map(row -> (Executable) () -> {
            String route = row.get("route");
            JsonNode body = read(route, publicRequest(route), 200);
            assertTrue(body.findValuesAsString(row.get("field")).contains(row.get("value")),
                    () -> route + " is missing the expected public content");
            assertNoAcademicDetails(body);
            assertNoSecrets(body);
            for (String value : List.of(NAME, student.getEmail(), BIRTH_DATE.toString(), BADGE_NAME)) {
                assertFalse(body.toString().contains(value), () -> route + " exposes " + value);
            }
            assertFalse(containsUri(body, earnedBadge.getUri()), () -> route + " links to a hidden award");
        }));
    }

    @After("@US-EST-31")
    public void removeFixtures() {
        answers.deleteAllById(results.stream().map(result -> result.answer().getId()).toList());
        attempts.deleteAllById(results.stream().map(result -> result.attempt().getId()).toList());
        leaderboards.deleteAllById(rankingIds);
        if (earnedBadge != null) {
            userBadges.deleteById(earnedBadge.getId());
        }
        if (badge != null) {
            badges.deleteById(badge.getId());
        }
        if (option != null) {
            options.deleteById(option.getId());
        }
        if (question != null) {
            questions.deleteById(question.getId());
        }
        if (exam != null) {
            tests.deleteById(exam.getId());
        }
        if (subject != null) {
            subjects.deleteById(subject.getId());
        }
        users.findByUsername(STUDENT).ifPresent(users::delete);
    }

    private void saveAttempt(User owner, TestAttempt.Status state) {
        Instant now = Instant.now();
        TestAttempt attempt = new TestAttempt();
        attempt.setUser(owner);
        attempt.setTest(exam);
        attempt.setStatus(state);
        attempt.setAttemptNumber(state == TestAttempt.Status.SUBMITTED ? 1 : 2);
        attempt.setStartedAt(now.minusSeconds(60));
        attempt.setQuestionOrderRecorded(true);
        attempt.setQuestionIds(List.of(question.getId()));
        attempt.setGradingSnapshotRecorded(true);
        attempt.setGradingQuestions(Set.of(new AttemptQuestion(question.getId(), RESULT_SCORE, option.getId(), QUESTION)));
        if (state == TestAttempt.Status.SUBMITTED) {
            attempt.setSubmittedAt(now);
            attempt.setScore(RESULT_SCORE);
            attempt.setCorrectCount(1);
            attempt.setIncorrectCount(0);
            attempt.setUnansweredCount(0);
        }
        attempt = attempts.save(attempt);

        AnswerAttempt answer = new AnswerAttempt();
        answer.setAttempt(attempt);
        answer.setQuestion(question);
        answer.setSelectedOption(option);
        answer.setAnsweredAt(now.minusSeconds(20));
        if (state == TestAttempt.Status.SUBMITTED) {
            answer.setIsCorrect(true);
            answer.setAwardedScore(BigDecimal.valueOf(RESULT_SCORE));
        }
        results.add(new AttemptFixture(owner, attempt, answers.save(answer)));
    }

    private void saveRanking(Leaderboard.LeaderboardType type, Subject rankingSubject, int score) {
        Leaderboard entry = new Leaderboard();
        entry.setUser(student);
        entry.setLeaderboardType(type);
        entry.setSubject(rankingSubject);
        entry.setRank(1);
        entry.setScore(score);
        rankingIds.add(leaderboards.save(entry).getId());
    }

    private void updatePreference(String field, boolean value) throws Exception {
        privacySettings.updatePreference(field, Boolean.toString(value), STUDENT);
        assertEquals(200, steps.result.andReturn().getResponse().getStatus(), "Updating " + field + " to " + value);
    }

    private MockHttpServletRequestBuilder profileRequest(String route) {
        return switch (route) {
            case "public profile" -> get("/users/search/publicProfile").param("username", STUDENT);
            case "user detail" -> get(student.getUri());
            case "user collection" -> get("/users").param("size", "100");
            case "exact search" -> get("/users/search/findByUsername").param("username", STUDENT);
            case "partial search" -> get("/users/search/findByUsernameContaining").param("text", STUDENT);
            case "test author" -> get(exam.getUri() + "/author");
            default -> throw new IllegalArgumentException("Unknown profile route: " + route);
        };
    }

    private MockHttpServletRequestBuilder attemptRequest(String route, AttemptFixture fixture) {
        String attempt = fixture.attempt().getUri();
        String answer = fixture.answer().getUri();
        String owner = fixture.owner().getUri();
        return switch (route) {
            case "attempt" -> get(attempt);
            case "attempt headers" -> head(attempt);
            case "review" -> get(attempt + "/review");
            case "attempt user" -> get(attempt + "/user");
            case "attempt test" -> get(attempt + "/test");
            case "answer" -> get(answer);
            case "answer headers" -> head(answer);
            case "answer attempt" -> get(answer + "/attempt");
            case "answer question" -> get(answer + "/question");
            case "selected option" -> get(answer + "/selectedOption");
            case "attempts by user" -> get("/testAttempts/search/findByUser").param("user", owner);
            case "answers by attempt" -> get("/answerAttempts/search/findByAttempt").param("attempt", attempt);
            case "absolute answer URI" -> get("/answerAttempts/search/findByAttempt")
                    .param("attempt", "http://localhost" + attempt);
            case "history" -> get("/testAttempts/search/myHistory").param("user", owner);
            default -> throw new IllegalArgumentException("Unknown academic route: " + route);
        };
    }

    private MockHttpServletRequestBuilder publicRequest(String route) {
        return switch (route) {
            case "public profile" -> profileRequest(route);
            case "test detail" -> get(exam.getUri());
            case "test detail projection" -> get(exam.getUri()).param("projection", "testDetail");
            case "test collection" -> get("/tests").param("size", "100");
            case "tests by author" -> get("/tests/search/findByAuthor").param("user", student.getUri());
            case "tests by subject" -> get("/tests/search/findBySubject").param("subject", subject.getUri());
            case "published tests by subject" -> get("/tests/search/findPublicPublishedBySubject")
                    .param("subject", subject.getUri());
            case "tests by title" -> get("/tests/search/findByTitleContaining").param("text", TITLE);
            case "catalog" -> get("/tests/search/catalog").param("text", TITLE).param("projection", "catalogTest");
            case "popular catalog" -> get("/tests/search/catalogByPopularity").param("text", TITLE)
                    .param("projection", "catalogTest");
            case "featured tests" -> get("/featuredTests");
            default -> throw new IllegalArgumentException("Unknown public route: " + route);
        };
    }

    private JsonNode read(String route, MockHttpServletRequestBuilder request, int status) throws Exception {
        var result = steps.mockMvc.perform(request.accept(MediaTypes.HAL_JSON)
                .with(AuthenticationStepDefs.authenticate())).andReturn();
        MockHttpServletResponse response = result.getResponse();
        assertEquals(status, response.getStatus(), () -> route + " [" + result.getRequest().getRequestURI()
                + "] as " + viewer);
        String content = response.getContentAsString();
        if (status != 200 && content.isBlank()) {
            return steps.mapper.createObjectNode();
        }
        return steps.mapper.readTree(content);
    }

    private void checkBadgeList(String route, MockHttpServletRequestBuilder request, int status, boolean maySeeAward)
            throws Exception {
        JsonNode body = read(route, request, status);
        assertEquals(status == 200 && maySeeAward, containsUri(body, earnedBadge.getUri()), route + " badge visibility");
    }

    private void checkRanking(String route, MockHttpServletRequestBuilder request, int score, String displayName)
            throws Exception {
        JsonNode body = read(route, request, 200);
        JsonNode row = body.path("_embedded").path("leaderboards").valueStream()
                .filter(entry -> entry.path("rank").asInt() == 1 && entry.path("score").asInt() == score)
                .findFirst().orElseThrow(() -> new AssertionError(route + " lost rank 1 with score " + score));
        assertEquals(displayName, row.path("username").asString(), route + " display name");
        if (displayName.equals("Anonymous student")) {
            assertFalse(row.hasNonNull("user") || row.hasNonNull("userId") || row.path("_links").hasNonNull("user")
                    || row.toString().contains(STUDENT) || containsUri(row, student.getUri()),
                    () -> route + " exposes the anonymous account: " + row);
        }
    }

    private void checkResultList(String route, MockHttpServletRequestBuilder request, int status, boolean answerList,
            boolean history) throws Exception {
        JsonNode body = read(route, request.param("size", "100"), status);
        for (AttemptFixture record : results) {
            boolean own = record.owner().getUsername().equals(viewer.equals("owner") ? STUDENT : viewer);
            boolean canRead = own || (!history && viewer.equals("admin"));
            boolean expected = status == 200 && canRead
                    && (!history || record.attempt().getStatus() == TestAttempt.Status.SUBMITTED);
            String uri = answerList ? record.answer().getUri() : record.attempt().getUri();
            assertEquals(expected, containsUri(body, uri), route + " visibility of " + uri);
        }
    }

    private static JsonNode findRecord(JsonNode body, String collection, String field, String value) {
        if (body.path(field).asString().equals(value)) {
            return body;
        }
        return body.path("_embedded").path(collection).valueStream()
                .filter(record -> record.path(field).asString().equals(value))
                .findFirst().orElseThrow(() -> new AssertionError("Response is missing " + field + " " + value));
    }

    private static void checkField(JsonNode record, String field, String expected) {
        if (expected == null) {
            assertFalse(record.hasNonNull(field), () -> "Unexpected value for " + field + ": " + record.get(field));
        } else {
            assertEquals(expected, record.path(field).asString(), field);
        }
    }

    private static void assertNoSecrets(JsonNode body) {
        for (String field : List.of("password", "passwordReset", "returnTo")) {
            assertTrue(body.findValues(field).isEmpty(), () -> "Response includes " + field);
        }
    }

    private void assertNoAcademicDetails(JsonNode body) {
        for (String field : List.of("attempts", "testAttempts", "answerAttempts", "attemptHistory", "testHistory",
                "detailedResults", "attemptNumber", "submittedAt", "correctCount", "incorrectCount", "score",
                "unansweredCount", "awardedScore", "selectedOption", "correctOption")) {
            assertFalse(body.findValues(field).stream().anyMatch(value -> !value.isNull()),
                    () -> "Response exposes " + field);
        }
        assertFalse(body.toString().contains(OPTION), "Response exposes a student's selected answer");
        assertFalse(containsUri(body, "/testAttempts/search/myHistory"), "Response links to private history");
        for (AttemptFixture result : results) {
            assertFalse(containsUri(body, result.attempt().getUri()), "Response links to a private attempt");
            assertFalse(containsUri(body, result.answer().getUri()), "Response links to a private answer");
        }
    }

    private static boolean containsUri(JsonNode body, String uri) {
        return Pattern.compile(Pattern.quote(uri) + "(?=[\"/?#{])").matcher(body.toString()).find();
    }

    private AttemptFixture resultFor(String username, TestAttempt.Status status) {
        return results.stream().filter(result -> result.owner().getUsername().equals(username)
                && result.attempt().getStatus() == status).findFirst().orElseThrow();
    }

    private record AttemptFixture(User owner, TestAttempt attempt, AnswerAttempt answer) {
    }
}
