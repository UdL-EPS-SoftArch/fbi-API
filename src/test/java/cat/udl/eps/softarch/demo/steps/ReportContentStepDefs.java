package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Question;
import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
import cat.udl.eps.softarch.demo.repository.ReportRepository;
import cat.udl.eps.softarch.demo.repository.SubjectRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.json.JSONObject;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** US-EST-32: report a test or one of its questions. */
public class ReportContentStepDefs {

    private final StepDefs steps;
    private final SubjectRepository subjectRepository;
    private final TestRepository testRepository;
    private final QuestionRepository questionRepository;
    private final ReportRepository reportRepository;
    private final UserRepository userRepository;

    private final Map<String, Test> tests = new LinkedHashMap<>();
    private final Map<String, Question> questions = new LinkedHashMap<>();
    // Report created last about each test, by its title
    private final Map<String, Long> lastReportByTest = new HashMap<>();
    private final List<Long> reportIds = new ArrayList<>();
    private Subject subject;

    public ReportContentStepDefs(StepDefs steps, SubjectRepository subjectRepository, TestRepository testRepository,
                                 QuestionRepository questionRepository, ReportRepository reportRepository,
                                 UserRepository userRepository) {
        this.steps = steps;
        this.subjectRepository = subjectRepository;
        this.testRepository = testRepository;
        this.questionRepository = questionRepository;
        this.reportRepository = reportRepository;
        this.userRepository = userRepository;
    }

    @Given("{string} has a published custom test {string} with a question {string}")
    public void publishedTestWithQuestion(String author, String title, String questionText) {
        Test test = newTest(author, title, Test.Status.PUBLISHED, true);
        Question question = new Question();
        question.setTest(test);
        question.setQuestionText(questionText);
        question.setOrderIndex(0);
        questions.put(questionText, questionRepository.save(question));
    }

    @Given("{string} has a draft custom test {string}")
    public void draftTest(String author, String title) {
        newTest(author, title, Test.Status.DRAFT, false);
    }

    @When("I report the test {string} with reason {string} and description {string}")
    public void reportTest(String title, String reason, String description) throws Exception {
        submit(title, new JSONObject()
                .put("test", tests.get(title).getUri())
                .put("reason", reason)
                .put("description", description));
    }

    @When("I report the question {string} of {string} with reason {string}")
    public void reportQuestion(String questionText, String title, String reason) throws Exception {
        submit(title, new JSONObject()
                .put("test", tests.get(title).getUri())
                .put("question", questions.get(questionText).getUri())
                .put("reason", reason));
    }

    @Then("my report about {string} is {string} with reason {string}")
    public void myReportIs(String title, String status, String reason) throws Exception {
        Long id = lastReportByTest.get(title);
        assertNotNull(id, "No report was created about " + title);
        JsonNode report = getJson("/reports/" + id);
        assertEquals(status, report.path("status").asString());
        assertEquals(reason, report.path("reason").asString());
    }

    /** Titles of the tests this scenario created for the author, for other report steps (US-ADM-20). */
    java.util.Set<String> testTitlesBy(String author) {
        java.util.Set<String> titles = new java.util.HashSet<>();
        tests.forEach((title, test) -> {
            if (test.getAuthor() != null && author.equals(test.getAuthor().getUsername())) {
                titles.add(title);
            }
        });
        return titles;
    }

    /** The report created last about the test, for other report steps (US-EST-43). */
    Long lastReportAbout(String title) {
        Long id = lastReportByTest.get(title);
        assertNotNull(id, "No report was created about " + title);
        return id;
    }

    @When("I list my reports")
    public void listMyReports() throws Exception {
        User me = userRepository.findByUsername(AuthenticationStepDefs.currentUsername).orElseThrow();
        steps.result = steps.mockMvc.perform(get("/reports/search/findByReporter")
                .param("user", me.getUri())
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @When("I list the reports with status {string}")
    public void listReportsWithStatus(String status) throws Exception {
        steps.result = steps.mockMvc.perform(get("/reports/search/findByStatus")
                .param("status", status)
                .param("size", "1000")
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @Then("the reports list contains a report about {string}")
    public void listContains(String title) throws Exception {
        assertEquals(200, steps.result.andReturn().getResponse().getStatus());
        String expected = "/reports/" + lastReportByTest.get(title);
        JsonNode items = body().path("_embedded").path("reports");
        boolean found = false;
        for (JsonNode item : items) {
            found |= item.path("_links").path("self").path("href").asString().endsWith(expected);
        }
        assertTrue(found, "The list does not contain " + expected);
    }

    @Given("the administrator resolves my report about {string}")
    public void adminResolves(String title) throws Exception {
        new AuthenticationStepDefs().iLoginAsWithPassword("admin", "password");
        // Through review and with a comment, as the report lifecycle requires (US-ADM-28)
        for (String body : List.of("{\"status\":\"IN_REVIEW\"}",
                "{\"status\":\"RESOLVED\",\"resolutionComment\":\"Fixed\"}")) {
            steps.result = steps.mockMvc.perform(patch("/reports/" + lastReportByTest.get(title))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body)
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()));
            assertEquals(200, steps.result.andReturn().getResponse().getStatus());
        }
    }

    // Untagged: the platform problem scenarios reuse these steps too
    @After
    public void cleanup() {
        reportRepository.deleteAllById(reportIds);
        questionRepository.deleteAll(questions.values());
        // By id: a test withdrawn during the scenario has a newer version than the one kept here
        testRepository.deleteAllById(tests.values().stream().map(Test::getId).toList());
        if (subject != null) {
            subjectRepository.delete(subject);
        }
    }

    private Test newTest(String author, String title, Test.Status status, boolean isPublic) {
        if (subject == null) {
            subject = new Subject();
            subject.setName("Report content subject");
            subject = subjectRepository.save(subject);
        }
        Test test = new Test();
        test.setSubject(subject);
        test.setAuthor(userRepository.findByUsername(author).orElseThrow());
        test.setTitle(title);
        test.setTestType(Test.TestType.CUSTOM);
        test.setStatus(status);
        test.setIsPublic(isPublic);
        test = testRepository.save(test);
        tests.put(title, test);
        return test;
    }

    private void submit(String title, JSONObject report) throws Exception {
        steps.result = steps.mockMvc.perform(post("/reports")
                .contentType(MediaType.APPLICATION_JSON)
                .content(report.toString())
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
        MockHttpServletResponse response = steps.result.andReturn().getResponse();
        String location = response.getHeader("Location");
        if (response.getStatus() == 201 && location != null) {
            Long id = Long.valueOf(location.substring(location.lastIndexOf('/') + 1));
            reportIds.add(id);
            lastReportByTest.put(title, id);
        }
    }

    private JsonNode getJson(String uri) throws Exception {
        steps.result = steps.mockMvc.perform(get(uri)
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
        assertEquals(200, steps.result.andReturn().getResponse().getStatus());
        return body();
    }

    private JsonNode body() throws Exception {
        return steps.mapper.readTree(steps.result.andReturn().getResponse().getContentAsString());
    }
}
