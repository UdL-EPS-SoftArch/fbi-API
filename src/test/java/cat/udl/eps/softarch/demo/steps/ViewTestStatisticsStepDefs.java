package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.AnswerAttempt;
import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.domain.AttemptQuestion;
import cat.udl.eps.softarch.demo.domain.Question;
import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.AnswerAttemptRepository;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

public class ViewTestStatisticsStepDefs {
    private static final String STATISTICS = "/testAttempts/search/testStatistics";
    private static final Instant STARTED_AT = Instant.parse("2025-01-02T10:00:00Z");

    private final StepDefs steps;
    private final SubjectRepository subjects;
    private final TestRepository tests;
    private final QuestionRepository questions;
    private final AnswerOptionRepository options;
    private final TestAttemptRepository attempts;
    private final AnswerAttemptRepository answers;
    private final UserRepository users;
    private final String fixturePrefix = "test-stats-" + UUID.randomUUID();
    private final Map<String, Test> fixtureTests = new HashMap<>();
    private final Map<String, QuestionFixture> fixtureQuestions = new LinkedHashMap<>();
    private final Map<String, User> fixtureStudents = new HashMap<>();
    private final List<Long> fixtureOptionIds = new ArrayList<>();
    private final List<Long> fixtureAttemptIds = new ArrayList<>();
    private final List<Long> fixtureAnswerIds = new ArrayList<>();
    private Subject subject;

    public ViewTestStatisticsStepDefs(StepDefs steps, SubjectRepository subjects, TestRepository tests,
                                      QuestionRepository questions, AnswerOptionRepository options,
                                      TestAttemptRepository attempts, AnswerAttemptRepository answers,
                                      UserRepository users) {
        this.steps = steps;
        this.subjects = subjects;
        this.tests = tests;
        this.questions = questions;
        this.options = options;
        this.attempts = attempts;
        this.answers = answers;
        this.users = users;
    }

    @Given("a {string} exam named {string} exists for per-test statistics")
    public void seedTest(String status, String title) {
        if (subject == null) {
            Subject fixture = new Subject();
            fixture.setName(fixturePrefix);
            subject = subjects.save(fixture);
        }
        Test test = new Test();
        test.setTitle(title);
        test.setSubject(subject);
        test.setAuthor(administrator());
        test.setTestType(Test.TestType.OFFICIAL);
        test.setStatus(Test.Status.valueOf(status));
        test.setIsPublic(test.getStatus() == Test.Status.PUBLISHED);
        if (test.getStatus() != Test.Status.DRAFT) {
            test.setPublishedAt(STARTED_AT.minusSeconds(3600));
        }
        fixtureTests.put(title, tests.save(test));
    }

    @Given("these questions exist for per-test statistics")
    public void seedQuestions(DataTable table) {
        for (Map<String, String> row : table.asMaps()) {
            Question question = new Question();
            question.setTest(fixtureTests.get(row.get("test")));
            question.setQuestionText(row.get("question"));
            question.setScore(Integer.parseInt(row.get("points")));
            question.setOrderIndex(fixtureQuestions.size());
            question = questions.save(question);
            AnswerOption correct = saveOption(question, true);
            AnswerOption wrong = saveOption(question, false);
            fixtureQuestions.put(row.get("question"), new QuestionFixture(question, correct, wrong));
        }
    }

    @Given("these attempts exist for per-test statistics")
    public void seedAttempts(DataTable table) {
        for (Map<String, String> row : table.asMaps()) {
            TestAttempt attempt = new TestAttempt();
            attempt.setTest(fixtureTests.get(row.get("test")));
            String account = row.get("account");
            attempt.setUser(account.equals("admin") ? administrator() : student(account));
            attempt.setAttemptType(TestAttempt.AttemptType.valueOf(row.get("type")));
            attempt.setStatus(TestAttempt.Status.valueOf(row.get("status")));
            attempt.setStartedAt(STARTED_AT);
            boolean submitted = attempt.getStatus() == TestAttempt.Status.SUBMITTED;
            String record = row.get("record");
            boolean hasSnapshot = record == null || "snapshot only".equals(record);
            boolean hasQuestionOrder = !"answers only".equals(record);
            List<AnswerAttempt> recordedAnswers = new ArrayList<>();
            List<Long> shownQuestionIds = new ArrayList<>();
            int score = 0;
            for (Map.Entry<String, QuestionFixture> entry : fixtureQuestions.entrySet()) {
                String outcome = row.get(entry.getKey());
                if (outcome == null) {
                    continue;
                }
                QuestionFixture fixture = entry.getValue();
                Question question = fixture.question();
                assertThat(question.getTest().getId()).isEqualTo(attempt.getTest().getId());
                AnswerOption selected = switch (outcome) {
                    case "correct" -> fixture.correct();
                    case "wrong" -> fixture.wrong();
                    case "blank" -> null;
                    default -> throw new IllegalArgumentException("Unknown answer outcome: " + outcome);
                };
                if (hasSnapshot) {
                    AttemptQuestion snapshot = new AttemptQuestion(question.getId(), question.getScore(),
                            fixture.correct().getId(), question.getQuestionText());
                    if (selected != null) {
                        snapshot.setSelectedOptionId(selected.getId());
                    }
                    attempt.getGradingQuestions().add(snapshot);
                }
                shownQuestionIds.add(question.getId());
                AnswerAttempt answer = new AnswerAttempt();
                answer.setQuestion(question);
                answer.setSelectedOption(selected);
                if (selected != null) {
                    answer.setAnsweredAt(STARTED_AT.plusSeconds(30));
                }
                if (submitted) {
                    boolean correct = "correct".equals(outcome);
                    int points = correct ? question.getScore() : 0;
                    answer.setIsCorrect(correct);
                    answer.setAwardedScore(BigDecimal.valueOf(points));
                    score += points;
                }
                if (record == null || (!hasSnapshot && selected != null)) {
                    recordedAnswers.add(answer);
                }
            }
            if (hasQuestionOrder) {
                attempt.setQuestionIds(shownQuestionIds);
                attempt.setQuestionOrderRecorded(true);
            }
            if (hasSnapshot) {
                attempt.setGradingSnapshotRecorded(true);
            }
            if (submitted) {
                attempt.setScore(score);
                attempt.setSubmittedAt(STARTED_AT.plusSeconds(60));
            }
            TestAttempt saved = attempts.save(attempt);
            fixtureAttemptIds.add(saved.getId());
            for (AnswerAttempt answer : recordedAnswers) {
                answer.setAttempt(saved);
                fixtureAnswerIds.add(answers.save(answer).getId());
            }
        }
    }

    @When("I request per-test statistics for {string}")
    public void requestStatistics(String test) throws Exception {
        requestStatisticsAt(fixtureTests.get(test).getUri());
    }

    @When("I request per-test statistics for a nonexistent test")
    public void requestNonexistentTestStatistics() throws Exception {
        requestStatisticsAt("/tests/0");
    }

    @Then("the per-test statistics show {int} attempts and {int} participating students")
    public void verifyParticipation(int attemptCount, int studentCount) throws Exception {
        steps.result.andExpect(jsonPath("$.attemptCount").value(attemptCount))
                .andExpect(jsonPath("$.participatingStudents").value(studentCount));
    }

    @Then("the per-test score statistics are")
    public void verifyScoreStatistics(DataTable table) throws Exception {
        Map<String, String> row = table.asMaps().getFirst();
        verifyScore("$.averageScore", row.get("average"));
        verifyScore("$.minScore", row.get("minimum"));
        verifyScore("$.maxScore", row.get("maximum"));
    }

    @Then("the per-question statistics are")
    public void verifyQuestionStatistics(DataTable table) throws Exception {
        JsonNode statistics = steps.mapper.readTree(steps.result.andReturn().getResponse().getContentAsString())
                .path("questionStatistics");
        List<Map<String, String>> expected = table.asMaps();
        assertThat(statistics.isArray()).isTrue();
        assertThat(statistics.size()).isEqualTo(expected.size());
        for (Map<String, String> row : expected) {
            long questionId = fixtureQuestions.get(row.get("question")).question().getId();
            List<JsonNode> matches = statistics.valueStream()
                    .filter(entry -> entry.path("questionId").isIntegralNumber()
                            && entry.path("questionId").asLong() == questionId)
                    .toList();
            assertThat(matches).as("statistics for question %s", row.get("question")).hasSize(1);
            JsonNode entry = matches.getFirst();
            JsonNode rate = entry.path("correctRate");
            String expectedRate = row.get("correctRate");
            if ("null".equals(expectedRate)) {
                assertThat(rate.isNull()).as("rate for question %s", row.get("question")).isTrue();
            } else {
                assertThat(rate.isNumber()).isTrue();
                assertThat(rate.asDouble()).as("rate for question %s", row.get("question"))
                        .isEqualTo(Double.parseDouble(expectedRate));
            }
            JsonNode flag = entry.path("possiblyWrong");
            assertThat(flag.isBoolean()).isTrue();
            assertThat(flag.asBoolean()).as("flag for question %s", row.get("question"))
                    .isEqualTo(Boolean.parseBoolean(row.get("possiblyWrong")));
        }
    }

    @After("@us-adm-25")
    public void deleteFixtures() {
        answers.deleteAllById(fixtureAnswerIds);
        attempts.deleteAllById(fixtureAttemptIds);
        options.deleteAllById(fixtureOptionIds);
        questions.deleteAllById(fixtureQuestions.values().stream().map(fixture -> fixture.question().getId()).toList());
        tests.deleteAllById(fixtureTests.values().stream().map(Test::getId).toList());
        if (subject != null) {
            subjects.deleteById(subject.getId());
        }
        users.deleteAllById(fixtureStudents.values().stream().map(User::getId).toList());
    }

    private void requestStatisticsAt(String uri) throws Exception {
        steps.result = steps.mockMvc.perform(get(STATISTICS)
                .queryParam("test", "http://localhost" + uri)
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    private void verifyScore(String path, String expected) throws Exception {
        if ("null".equals(expected)) {
            steps.result.andExpect(jsonPath(path).value(nullValue()));
        } else {
            steps.result.andExpect(jsonPath(path).isNumber())
                    .andExpect(jsonPath(path).value(equalTo(Double.parseDouble(expected)), Double.class));
        }
    }

    private AnswerOption saveOption(Question question, boolean correct) {
        AnswerOption option = new AnswerOption();
        option.setQuestion(question);
        option.setOptionText(correct ? "Correct option" : "Wrong option");
        option.setIsCorrect(correct);
        option.setOrderIndex(correct ? 0 : 1);
        AnswerOption saved = options.save(option);
        fixtureOptionIds.add(saved.getId());
        return saved;
    }

    private User administrator() {
        return users.findByUsername("admin").orElseThrow();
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

    private record QuestionFixture(Question question, AnswerOption correct, AnswerOption wrong) {}
}
