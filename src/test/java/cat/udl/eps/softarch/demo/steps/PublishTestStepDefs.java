package cat.udl.eps.softarch.demo.steps;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.domain.Question;
import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
import cat.udl.eps.softarch.demo.repository.SubjectRepository;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.json.JSONException;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class PublishTestStepDefs {
    private final StepDefs stepDefs;
    private final UserRepository userRepository;
    private final SubjectRepository subjectRepository;
    private final TestRepository testRepository;
    private final QuestionRepository questionRepository;
    private final AnswerOptionRepository answerOptionRepository;
    private final JdbcTemplate jdbc;
    private JSONObject rememberedChecklist;

    private final TestAttemptRepository testAttemptRepository;

    public PublishTestStepDefs(StepDefs stepDefs, UserRepository userRepository,
                               SubjectRepository subjectRepository, TestRepository testRepository,
                               QuestionRepository questionRepository,
                               AnswerOptionRepository answerOptionRepository, JdbcTemplate jdbc,
                               TestAttemptRepository testAttemptRepository) {
        this.testAttemptRepository = testAttemptRepository;
        this.stepDefs = stepDefs;
        this.userRepository = userRepository;
        this.subjectRepository = subjectRepository;
        this.testRepository = testRepository;
        this.questionRepository = questionRepository;
        this.answerOptionRepository = answerOptionRepository;
        this.jdbc = jdbc;
    }

    @Given("There is a subject named {string}")
    public void thereIsASubjectNamed(String name) {
        if (subjectRepository.findByName(name).isEmpty()) {
            Subject subject = new Subject();
            subject.setName(name);
            subjectRepository.save(subject);
        }
    }

    @And("I have a draft {string} test {string} in subject {string}")
    public void iHaveADraftTestInSubject(String type, String title, String subjectName) {
        Test test = new Test();
        test.setTitle(title);
        test.setSubject(subjectRepository.findByName(subjectName).getFirst());
        test.setAuthor(userRepository.findByUsername(AuthenticationStepDefs.currentUsername).orElseThrow());
        test.setTestType(Test.TestType.valueOf(type));
        test.setStatus(Test.Status.DRAFT);
        testRepository.save(test);
    }

    // The question is created through the API so that its event handlers run (max score);
    // its options are stored directly, they are not under test here
    @When("I add a question to test {string} worth {int} points with {int} options, {int} of them correct")
    public void iAddAQuestionToTest(String title, int score, int options, int correct) throws Throwable {
        Test test = findTest(title);
        JSONObject question = new JSONObject()
                .put("test", test.getUri())
                .put("questionText", "Question worth " + score)
                .put("score", score);

        String location = stepDefs.mockMvc.perform(
                post("/questions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(question.toString())
                        .characterEncoding(StandardCharsets.UTF_8)
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print())
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");

        Long questionId = Long.valueOf(location.substring(location.lastIndexOf('/') + 1));
        Question created = questionRepository.listByTestId(test.getId()).stream()
                .filter(q -> q.getId().equals(questionId))
                .findFirst().orElseThrow();
        for (int i = 0; i < options; i++) {
            AnswerOption option = new AnswerOption();
            option.setQuestion(created);
            option.setOptionText("Option " + (i + 1));
            option.setIsCorrect(i < correct);
            option.setOrderIndex(i);
            answerOptionRepository.save(option);
        }
    }

    @Given("The draft test {string} is public")
    public void theDraftTestIsPublic(String title) {
        Test test = findTest(title);
        test.setIsPublic(true);
        testRepository.save(test);
    }

    @Given("I add {int} valid questions worth {int} points each to test {string}")
    public void iAddValidQuestions(int count, int score, String title) throws Throwable {
        for (int i = 0; i < count; i++) {
            iAddAQuestionToTest(title, score, 2, 1);
        }
    }

    @Given("The test {string} has one fewer question than the publication minimum")
    public void theTestIsBelowThePublicationMinimum(String title) throws Throwable {
        iAddValidQuestions(expectedPublicationMinimum() - 1, 1, title);
    }

    @Given("The test {string} meets the minimum with two and six option questions and a zero-point question")
    public void theTestMeetsThePublicationMinimum(String title) throws Throwable {
        iAddAQuestionToTest(title, 0, 2, 1);
        iAddAQuestionToTest(title, 1, 6, 1);
        iAddValidQuestions(expectedPublicationMinimum() - 2, 1, title);
    }

    private int expectedPublicationMinimum() {
        return Integer.getInteger("publication.test.expected-minimum", 5);
    }

    @Given("Question {int} of test {string} has a stored blank statement and negative score")
    public void theStoredQuestionHasABlankStatementAndNegativeScore(int number, String title) {
        Test test = findTest(title);
        Question question = questionRepository.listByTestId(test.getId()).get(number - 1);
        // The editing API already rejects these values. Seed a legacy question to exercise publication.
        assertEquals(1, jdbc.update("UPDATE question SET question_text = ?, score = ? WHERE id = ?",
                "   ", -1, question.getId()));
        testRepository.updateMaxScore(test.getId(), questionRepository.sumScoresByTestId(test.getId()).intValue());
    }

    @When("I publish the test {string} with public visibility {string}")
    public void iPublishTheTest(String title, String isPublic) throws Throwable {
        patchTest(title, new JSONObject()
                .put("status", "PUBLISHED")
                .put("isPublic", Boolean.parseBoolean(isPublic)));
    }

    @When("I publish the test {string} with a blank title and no subject")
    public void iPublishTheTestWithoutTitleAndSubject(String title) throws Throwable {
        patchTest(title, new JSONObject()
                .put("status", "PUBLISHED")
                .put("title", "   ")
                .put("subject", JSONObject.NULL));
    }

    private void patchTest(String title, JSONObject changes) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                patch(findTest(title).getUri())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(changes.toString())
                        .characterEncoding(StandardCharsets.UTF_8)
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @When("I open the publication check of test {string}")
    public void iOpenThePublicationCheck(String title) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get(findTest(title).getUri() + "/publicationCheck")
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @And("The publication check is not publishable")
    public void thePublicationCheckIsNotPublishable() throws Throwable {
        stepDefs.result.andExpect(jsonPath("$.publishable").value(false));
    }

    @Then("The publication check is publishable")
    public void thePublicationCheckIsPublishable() throws Throwable {
        stepDefs.result.andExpect(jsonPath("$.publishable").value(true));
        assertThat(readFailures(publicationResponse())).isEmpty();
    }

    @Then("I remember the publication checklist")
    public void iRememberThePublicationChecklist() throws Exception {
        rememberedChecklist = publicationResponse();
    }

    @Then("The failed requirements match the remembered checklist")
    public void theFailedRequirementsMatchTheRememberedChecklist() throws Exception {
        assertThat(rememberedChecklist.getBoolean("publishable")).isFalse();
        assertThat(readFailures(publicationResponse()))
                .containsExactlyInAnyOrderElementsOf(readFailures(rememberedChecklist));
    }

    @Then("The publication failures for test {string} are exactly")
    public void thePublicationFailuresAreExactly(String title, DataTable table) throws Exception {
        Test test = findTest(title);
        List<Question> questions = questionRepository.listByTestId(test.getId());
        List<FailedRequirement> expectedFailures = table.asMaps().stream().map(row -> {
            String code = row.get("code");
            String questionNumber = row.get("question");
            if (questionNumber == null) {
                return new FailedRequirement(code, "TEST", row.get("field"), null, test.getUri());
            }
            int number = Integer.parseInt(questionNumber);
            return new FailedRequirement(code, "QUESTION", null, number, questions.get(number - 1).getUri());
        }).toList();
        assertThat(readFailures(publicationResponse())).containsExactlyInAnyOrderElementsOf(expectedFailures);
    }

    private JSONObject publicationResponse() throws Exception {
        return new JSONObject(stepDefs.result.andReturn().getResponse().getContentAsString());
    }

    private List<FailedRequirement> readFailures(JSONObject checklist) throws JSONException {
        var requirements = checklist.getJSONArray("requirements");
        List<FailedRequirement> failures = new ArrayList<>();
        for (int i = 0; i < requirements.length(); i++) {
            JSONObject requirement = requirements.getJSONObject(i);
            if (!requirement.getBoolean("passed")) {
                JSONObject target = requirement.getJSONObject("target");
                Integer number = target.isNull("number") ? null : target.getInt("number");
                String field = target.isNull("field") ? null : target.getString("field");
                failures.add(new FailedRequirement(requirement.getString("code"), target.getString("type"),
                        field, number, target.getString("uri")));
            }
        }
        return failures;
    }

    private record FailedRequirement(String code, String type, String field, Integer number, String uri) {
    }

    @And("The requirement {string} is passed")
    public void theRequirementIsPassed(String message) throws Throwable {
        stepDefs.result.andExpect(jsonPath(
                "$.requirements[?(@.message == '" + message + "' && @.passed == true)]").isNotEmpty());
    }

    @And("The requirement {string} is failed and points to question {int}")
    public void theRequirementIsFailedAndPointsToQuestion(String message, int number) throws Throwable {
        stepDefs.result.andExpect(jsonPath(
                "$.requirements[?(@.message == '" + message + "' && @.passed == false "
                        + "&& @.target.type == 'QUESTION' && @.target.number == " + number + ")]").isNotEmpty());
    }

    @And("The requirement {string} is failed and points to the field {string}")
    public void theRequirementIsFailedAndPointsToTheField(String message, String field) throws Throwable {
        stepDefs.result.andExpect(jsonPath(
                "$.requirements[?(@.message == '" + message + "' && @.passed == false "
                        + "&& @.target.type == 'TEST' && @.target.field == '" + field + "')]").isNotEmpty());
    }

    @Then("The test {string} has a maximum score of {int}")
    public void theTestHasAMaximumScoreOf(String title, int maxScore) {
        assertEquals(maxScore, findTest(title).getMaxScore());
    }

    @And("The test {string} has status {string}")
    public void theTestHasStatus(String title, String status) {
        assertEquals(Test.Status.valueOf(status), findTest(title).getStatus());
    }

    @And("The test {string} is a private custom test authored by {string}")
    public void theTestIsAPrivateCustomTestAuthoredBy(String title, String username) {
        Test test = findTest(title);
        assertEquals(Test.TestType.CUSTOM, test.getTestType());
        assertEquals(username, test.getAuthor().getUsername());
        assertEquals(Boolean.FALSE, test.getIsPublic());
    }

    @When("I submit the official test {string} in subject {string} for year {string}")
    public void iSubmitTheOfficialTest(String title, String subjectName, String year) throws Throwable {
        JSONObject test = new JSONObject()
                .put("title", title)
                .put("subject", subjectRepository.findByName(subjectName).getFirst().getUri())
                .put("testType", "OFFICIAL")
                .put("description", "Questions of the final exam")
                .put("difficulty", "HARD")
                .put("tags", new JSONArray().put("exam"))
                .put("source", "Final exam, June 2025");
        if (!year.isEmpty()) {
            test.put("year", Integer.parseInt(year));
        }
        stepDefs.result = stepDefs.mockMvc.perform(
                post("/tests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(test.toString())
                        .characterEncoding(StandardCharsets.UTF_8)
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @And("The test {string} is an official test of {int} with the submitted metadata")
    public void theTestIsAnOfficialTestWithMetadata(String title, int year) {
        Test test = findTest(title);
        assertEquals(Test.TestType.OFFICIAL, test.getTestType());
        assertEquals(year, test.getYear());
        assertEquals("Questions of the final exam", test.getDescription());
        assertEquals(Test.Difficulty.HARD, test.getDifficulty());
        assertEquals(Set.of("exam"), test.getTags());
        assertEquals("Final exam, June 2025", test.getSource());
    }

    @When("I change the subject of the test {string} to {string}")
    public void iChangeTheSubjectOfTheTest(String title, String subjectName) throws Throwable {
        JSONObject changes = new JSONObject()
                .put("subject", subjectRepository.findByName(subjectName).getFirst().getUri());
        stepDefs.result = stepDefs.mockMvc.perform(
                patch(findTest(title).getUri())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(changes.toString())
                        .characterEncoding(StandardCharsets.UTF_8)
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @When("I change the type of the test {string} to {string}")
    public void iChangeTheTypeOfTheTest(String title, String type) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                patch(findTest(title).getUri())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("testType", type).toString())
                        .characterEncoding(StandardCharsets.UTF_8)
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @And("The test {string} belongs to the subject {string}")
    public void theTestBelongsToTheSubject(String title, String subjectName) {
        assertEquals(subjectRepository.findByName(subjectName).getFirst().getId(),
                findTest(title).getSubject().getId());
    }

    @And("A student has submitted the test {string}")
    public void aStudentHasSubmittedTheTest(String title) {
        TestAttempt attempt = new TestAttempt();
        attempt.setTest(findTest(title));
        attempt.setUser(userRepository.findByUsername("demo").orElseThrow());
        attempt.setAttemptType(TestAttempt.AttemptType.REGULAR);
        attempt.setStatus(TestAttempt.Status.SUBMITTED);
        testAttemptRepository.save(attempt);
    }

    private Test findTest(String title) {
        return testRepository.findByTitle(title).getFirst();
    }
}
