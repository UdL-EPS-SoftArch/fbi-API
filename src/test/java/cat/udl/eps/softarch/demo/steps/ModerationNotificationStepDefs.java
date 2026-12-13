package cat.udl.eps.softarch.demo.steps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.repository.NotificationRepository;
import cat.udl.eps.softarch.demo.repository.SubjectRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import tools.jackson.databind.JsonNode;

public class ModerationNotificationStepDefs {
    private static final String SUBJECT = "Your test was withdrawn by moderation";

    private final StepDefs stepDefs;
    private final TestRepository testRepository;
    private final SubjectRepository subjectRepository;
    private final NotificationRepository notificationRepository;
    private final RecoveryTestConfiguration.TestMailbox mailbox;
    private final Clock clock;
    private long notificationsBefore;

    public ModerationNotificationStepDefs(StepDefs stepDefs, TestRepository testRepository,
                                          SubjectRepository subjectRepository,
                                          NotificationRepository notificationRepository,
                                          RecoveryTestConfiguration.TestMailbox mailbox, Clock clock) {
        this.stepDefs = stepDefs;
        this.testRepository = testRepository;
        this.subjectRepository = subjectRepository;
        this.notificationRepository = notificationRepository;
        this.mailbox = mailbox;
        this.clock = clock;
    }

    @Given("a published custom test {string} whose author account no longer exists")
    public void anOrphanTest(String title) {
        Test test = new Test();
        test.setTitle(title);
        test.setSubject(subjectRepository.findByName("Orphan subject").getFirst());
        test.setTestType(Test.TestType.CUSTOM);
        test.setStatus(Test.Status.PUBLISHED);
        test.setIsPublic(true);
        testRepository.save(test);
        mailbox.messages.clear();
        notificationsBefore = notificationRepository.count();
    }

    @When("the administrator withdraws the test {string} with reason {string}")
    public void withdraw(String title, String reason) throws Throwable {
        mailbox.messages.clear();
        stepDefs.result = stepDefs.mockMvc.perform(
                patch(testRepository.findByTitle(title).getFirst().getUri())
                        .queryParam("confirmed", "true") // sensitive action (US-ADM-03)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new JSONObject().put("status", "WITHDRAWN").put("moderationReason", reason).toString())
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @When("I open my notifications")
    public void openNotifications() throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get("/notifications")
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @And("my notifications have one about {string} with reason {string} and today's date")
    public void notificationsMention(String title, String reason) throws Exception {
        JsonNode body = stepDefs.mapper.readTree(stepDefs.result.andReturn().getResponse().getContentAsString());
        List<String> messages = new ArrayList<>();
        body.path("_embedded").path("notifications").forEach(n -> messages.add(n.path("message").asString()));
        assertEquals(1, messages.size(), messages.toString());
        assertEquals("Your test \"" + title + "\" was withdrawn by moderation on " + LocalDate.now(clock)
                + ". Reason: " + reason, messages.getFirst());
    }

    @And("the author of {string} received an email with the same title, reason and date")
    public void authorReceivedEmail(String title) throws InterruptedException {
        SimpleMailMessage message = mailbox.messages.poll(5, TimeUnit.SECONDS);
        assertNotNull(message, "Moderation email");
        assertEquals(SUBJECT, message.getSubject());
        assertEquals(testRepository.findByTitle(title).getFirst().getAuthor().getEmail(), message.getTo()[0]);
        String text = message.getText();
        assertTrue(text.contains("\"" + title + "\""), text);
        assertTrue(text.contains("Reason: Inappropriate content"), text);
        assertTrue(text.contains(LocalDate.now(clock).toString()), text);
    }

    @And("no notification or email was created for {string}")
    public void nothingWasSent(String title) throws InterruptedException {
        assertEquals(notificationsBefore, notificationRepository.count());
        // The email would be sent asynchronously after the withdrawal commits
        assertEquals(null, mailbox.messages.poll(1500, TimeUnit.MILLISECONDS), "Unexpected email for " + title);
    }
}
