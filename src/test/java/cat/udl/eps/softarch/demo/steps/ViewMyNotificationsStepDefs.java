package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Notification;
import cat.udl.eps.softarch.demo.repository.NotificationRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.NotificationCleanupService;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.hateoas.MediaTypes;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

public class ViewMyNotificationsStepDefs {
    private final StepDefs steps;
    private final UserRepository users;
    private final NotificationRepository notifications;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final Map<String, Long> ids = new LinkedHashMap<>();

    public ViewMyNotificationsStepDefs(StepDefs steps, UserRepository users, NotificationRepository notifications,
                                       JdbcTemplate jdbc, Clock clock) {
        this.steps = steps;
        this.users = users;
        this.notifications = notifications;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Given("the following inbox notifications")
    public void seedNotifications(DataTable table) {
        for (var row : table.asMaps()) {
            var notification = new Notification();
            notification.setRecipient(users.findByUsername(row.get("recipient")).orElseThrow());
            notification.setMessage(row.get("message"));
            notification.setSeen(Boolean.valueOf(row.get("seen")));
            Long id = notifications.save(notification).getId();
            ids.put(notification.getMessage(), id);
            // Set the age after JPA auditing has populated createdAt.
            var createdAt = clock.instant().minus(Long.parseLong(row.get("age in days")), ChronoUnit.DAYS);
            jdbc.update("UPDATE notification SET created_at = ? WHERE id = ?", createdAt, id);
        }
    }

    @Given("the administrator sends {string} to {string} linking to {string}")
    public void sendNotification(String message, String recipient, String target) throws Exception {
        var user = users.findByUsername(recipient).orElseThrow();
        var body = Map.of("recipient", user.getUri(), "message", message, "targetUrl", target);
        var response = steps.mockMvc.perform(post("/notifications")
                        .with(httpBasic("admin", "password"))
                        .contentType(APPLICATION_JSON).content(steps.mapper.writeValueAsBytes(body)))
                .andExpect(status().isCreated()).andReturn().getResponse();
        String location = response.getHeader("Location");
        ids.put(message, Long.valueOf(location.substring(location.lastIndexOf('/') + 1)));
    }

    @After("@US-EST-47")
    public void removeFixtures() {
        ids.values().forEach(id -> jdbc.update("DELETE FROM notification WHERE id = ?", id));
    }

    @When("I open my notification list")
    public void openInbox() throws Exception {
        search("findMine");
    }

    @When("I request the notification search {string}")
    public void search(String search) throws Exception {
        steps.result = steps.mockMvc.perform(get("/notifications/search/{search}", search)
                .accept(MediaTypes.HAL_JSON).with(AuthenticationStepDefs.authenticate()));
    }

    @Then("my notification messages in order are {string}")
    public void checkInbox(String messages) throws Exception {
        var expected = List.of(messages.split(", "));
        steps.result.andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(expected.size()))
                .andExpect(result -> {
                    var embedded = steps.mapper.readTree(result.getResponse().getContentAsString())
                            .path("_embedded").path("notifications");
                    assertEquals(expected, embedded.valueStream().map(item -> item.path("message").asString()).toList(),
                            result.getResponse().getContentAsString());
                });
    }

    @Then("the first notification links to {string}")
    public void checkTarget(String target) throws Exception {
        steps.result.andExpect(jsonPath("$._embedded.notifications[0].targetUrl").value(target));
    }

    @Then("my unread notification total is {int} with a page size of {int}")
    public void checkUnreadCount(int total, int size) throws Exception {
        steps.result = steps.mockMvc.perform(get("/notifications/search/findUnseenMine")
                        .param("size", Integer.toString(size))
                        .accept(MediaTypes.HAL_JSON).with(AuthenticationStepDefs.authenticate()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.size").value(size))
                .andExpect(jsonPath("$.page.totalElements").value(total));
    }

    @When("I try to mark notification {string} as read")
    public void requestRead(String message) throws Exception {
        steps.result = steps.mockMvc.perform(patch("/notifications/{id}", ids.get(message))
                .with(AuthenticationStepDefs.authenticate()).accept(APPLICATION_JSON)
                .contentType(APPLICATION_JSON).content("{\"seen\":true}"));
    }

    @When("I mark notification {string} as read")
    public void markRead(String message) throws Exception {
        requestRead(message);
        steps.result.andExpect(status().is2xxSuccessful());
    }

    @Then("notification {string} is stored as {word}")
    public void checkSeen(String message, String state) {
        assertEquals(state.equals("read"), jdbc.queryForObject(
                "SELECT seen FROM notification WHERE id = ?", Boolean.class, ids.get(message)));
    }

    @When("the scheduled notification cleanup runs")
    public void runCleanup() {
        var scheduler = steps.wac.getBean(ScheduledAnnotationBeanPostProcessor.class);
        String taskName = NotificationCleanupService.class.getName() + ".cleanupNotifications";
        scheduler.getScheduledTasks().stream()
                .map(task -> task.getTask())
                .filter(task -> taskName.equals(task.toString()))
                .findFirst().orElseThrow(() -> new AssertionError("Missing scheduled cleanupNotifications task"))
                .getRunnable().run();
    }

    @Then("the remaining inbox notifications are {string}")
    public void checkRemaining(String messages) {
        var remaining = ids.entrySet().stream()
                .filter(entry -> notifications.existsById(entry.getValue()))
                .map(Map.Entry::getKey).toList();
        assertEquals(List.of(messages.split(", ")), remaining);
    }
}
