package cat.udl.eps.softarch.demo.steps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

import cat.udl.eps.softarch.demo.domain.Notification;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.repository.NotificationRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.When;
import org.json.JSONObject;
import org.springframework.http.MediaType;

/** US-ADM-32: the moderation notification of the author. */
public class ModerationAuthorNotificationStepDefs {
    private final StepDefs stepDefs;
    private final TestRepository testRepository;
    private final UserRepository userRepository;
    private final NotificationRepository notificationRepository;

    public ModerationAuthorNotificationStepDefs(StepDefs stepDefs, TestRepository testRepository,
                                                UserRepository userRepository,
                                                NotificationRepository notificationRepository) {
        this.stepDefs = stepDefs;
        this.testRepository = testRepository;
        this.userRepository = userRepository;
        this.notificationRepository = notificationRepository;
    }

    @When("the administrator withdraws the test {string} without a reason")
    public void withdrawWithoutReason(String title) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                        patch(testRepository.findByTitle(title).getFirst().getUri())
                                .queryParam("confirmed", "true")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(new JSONObject().put("status", "WITHDRAWN").toString())
                                .accept(MediaType.APPLICATION_JSON)
                                .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @And("my notifications never mention {string}")
    public void notificationsNeverMention(String text) throws Exception {
        String body = stepDefs.result.andReturn().getResponse().getContentAsString();
        assertFalse(body.contains(text), body);
    }

    @And("{string} has no notifications")
    public void hasNoNotifications(String username) {
        var user = userRepository.findByUsername(username).orElseThrow();
        for (Notification notification : notificationRepository.findAll()) {
            assertFalse(user.getId().equals(notification.getRecipient().getId()), notification.getMessage());
        }
    }

    @And("the test {string} is withdrawn with the stored reason {string}")
    public void theTestIsWithdrawn(String title, String reason) {
        Test test = testRepository.findByTitle(title).getFirst();
        assertEquals(Test.Status.WITHDRAWN, test.getStatus());
        assertEquals(reason, test.getModerationReason());
    }
}
