package cat.udl.eps.softarch.demo.steps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.repository.SubjectRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.http.MediaType;

/** US-ADM-19: the moderation list of custom tests. */
public class StudentTestsModerationStepDefs {
    private static final String PROJECTION = "projection=moderationTest&size=100";

    private final List<Test> created = new ArrayList<>();
    private Subject subject;
    private final StepDefs stepDefs;
    private final TestRepository testRepository;
    private final SubjectRepository subjectRepository;
    private final UserRepository userRepository;

    public StudentTestsModerationStepDefs(StepDefs stepDefs, TestRepository testRepository,
                                          SubjectRepository subjectRepository, UserRepository userRepository) {
        this.stepDefs = stepDefs;
        this.testRepository = testRepository;
        this.subjectRepository = subjectRepository;
        this.userRepository = userRepository;
    }

    @Given("{string} has a private published and a withdrawn custom test {string} and {string}")
    public void hasPrivateAndWithdrawn(String author, String privateTitle, String withdrawnTitle) {
        save(author, privateTitle, Test.Status.PUBLISHED);
        save(author, withdrawnTitle, Test.Status.WITHDRAWN);
    }

    private void save(String author, String title, Test.Status status) {
        if (subject == null) {
            subject = new Subject();
            subject.setName("Moderation list subject");
            subject = subjectRepository.save(subject);
        }
        Test test = new Test();
        test.setSubject(subject);
        test.setAuthor(userRepository.findByUsername(author).orElseThrow());
        test.setTitle(title);
        test.setTestType(Test.TestType.CUSTOM);
        test.setStatus(status);
        test.setIsPublic(false);
        test.setPublishedAt(Instant.now());
        created.add(testRepository.save(test));
    }

    @After
    public void cleanup() {
        testRepository.deleteAll(created);
        if (subject != null) {
            subjectRepository.delete(subject);
        }
    }

    @When("I list the custom tests for moderation")
    public void iListTheCustomTests() throws Throwable {
        request("/tests/search/customForModeration?" + PROJECTION);
    }

    @When("I list the custom tests for moderation sorted by open reports")
    public void iListSortedByReports() throws Throwable {
        request("/tests/search/customForModerationByReports?" + PROJECTION);
    }

    @When("I open the questions of the test {string}")
    public void iOpenTheQuestions(String title) throws Throwable {
        String uri = testRepository.findByTitle(title).getFirst().getUri();
        request("/questions/search/findByTest?size=100&test=" + uri);
    }

    @Then("The moderation list has the tests {string}")
    public void theListHasTheTests(String expected) throws Exception {
        List<String> titles = new ArrayList<>();
        JSONArray tests = embedded("tests");
        for (int i = 0; i < tests.length(); i++) {
            titles.add(tests.getJSONObject(i).getString("title"));
        }
        titles.sort(String::compareTo);
        assertEquals(expected, String.join(", ", titles));
    }

    @Then("The moderation entry {string} shows author {string}, visibility {string}, status {string} "
            + "and {int} open reports")
    public void theEntryShows(String title, String author, String visibility, String status, int reports)
            throws Exception {
        JSONArray tests = embedded("tests");
        for (int i = 0; i < tests.length(); i++) {
            JSONObject test = tests.getJSONObject(i);
            if (title.equals(test.getString("title"))) {
                assertEquals(author, test.getString("author"));
                assertEquals("public".equals(visibility), test.getBoolean("isPublic"));
                assertEquals(status, test.getString("status"));
                assertEquals(reports, test.getLong("openReports"));
                assertFalse(test.getString("subject").isBlank());
                if (title.endsWith("Private test") || title.equals("Withdrawn test")) {
                    assertFalse(test.isNull("publishedAt"));
                }
                return;
            }
        }
        throw new AssertionError("Not listed: " + title);
    }

    @Then("The moderation list starts with {string}")
    public void theListStartsWith(String expected) throws Exception {
        JSONArray tests = embedded("tests");
        List<String> first = new ArrayList<>();
        for (int i = 0; i < expected.split(", ").length; i++) {
            JSONObject test = tests.getJSONObject(i);
            first.add(test.getString("title") + ":" + test.getLong("openReports"));
        }
        assertEquals(expected, String.join(", ", first));
    }

    @Then("The questions listed include {string}")
    public void theQuestionsInclude(String text) throws Exception {
        assertTrue(stepDefs.result.andReturn().getResponse().getContentAsString().contains(text));
    }

    private JSONArray embedded(String rel) throws Exception {
        String body = stepDefs.result.andReturn().getResponse().getContentAsString();
        return new JSONObject(body).getJSONObject("_embedded").getJSONArray(rel);
    }

    private void request(String uri) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(get(java.net.URI.create(uri))
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }
}
