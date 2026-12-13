package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Badge;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.domain.UserBadge;
import cat.udl.eps.softarch.demo.repository.BadgeRepository;
import cat.udl.eps.softarch.demo.repository.UserBadgeRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class EarnBadgesStepDefs {
    private final StepDefs steps;
    private final AuthenticationStepDefs authentication;
    private final SubjectLeaderboardParticipationStepDefs participation;
    private final BadgeRepository badges;
    private final UserBadgeRepository awards;
    private final UserRepository users;
    private final JdbcTemplate jdbc;
    private final String badgeName = "Official achievement " + UUID.randomUUID();
    private UserBadge existingAward;

    public EarnBadgesStepDefs(StepDefs steps, AuthenticationStepDefs authentication,
                             SubjectLeaderboardParticipationStepDefs participation, BadgeRepository badges,
                             UserBadgeRepository awards, UserRepository users, JdbcTemplate jdbc) {
        this.steps = steps;
        this.authentication = authentication;
        this.participation = participation;
        this.badges = badges;
        this.awards = awards;
        this.users = users;
        this.jdbc = jdbc;
    }

    @Given("an active award badge with requirement {string} and threshold {int}")
    public void createActiveBadge(String type, int threshold) {
        seedBadge(type, threshold, true);
    }

    @When("the administrator adds a badge for one perfect official test")
    public void addBadge() throws Exception {
        authenticate("admin");
        sendJson(post("/badges"), Map.of("name", badgeName, "requirementType", "PERFECT_SCORES",
                "requirementValue", 1, "isActive", true)).andExpect(status().isCreated());
    }

    @When("the administrator reactivates a badge for one perfect official test")
    public void reactivateBadge() throws Exception {
        seedBadge("PERFECT_SCORES", 1, false);
        changeAvailability(true);
    }

    @Given("the administrator deactivates the award badge")
    public void deactivateBadge() throws Exception {
        changeAvailability(false);
    }

    @When("{string} requests a direct badge award for {string}")
    public void requestAward(String actor, String recipient) throws Exception {
        authenticate(actor);
        steps.result = sendJson(post("/userBadges"),
                Map.of("user", user(recipient).getUri(), "badge", badge().getUri()));
    }

    @Given("{string} already owns the award badge")
    public void seedAward(String owner) {
        UserBadge award = new UserBadge();
        award.setBadge(badge());
        award.setUser(user(owner));
        award.setEarnedAt(Instant.now());
        existingAward = awards.save(award);
    }

    @When("{string} tries to transfer the award badge to {string}")
    public void transferAward(String owner, String recipient) throws Exception {
        authenticate(owner);
        steps.result = sendJson(patch(existingAward.getUri()), Map.of("user", user(recipient).getUri()));
    }

    @Then("{string} has {int} award(s) for the badge")
    public void expectAwards(String recipient, int count) {
        assertEquals(count, awards.countOwned(user(recipient).getId(), badge().getId()),
                "Number of stored badge awards for " + recipient);
    }

    @Then("{string} has {int} notification(s) for the badge")
    public void expectNotifications(String recipient, int count) throws Exception {
        // These students are created for this scenario and have no other notification activity.
        var result = steps.mockMvc.perform(get("/notifications").accept(MediaType.APPLICATION_JSON)
                        .with(httpBasic(user(recipient).getUsername(), "password")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(count));
        if (count > 0) {
            result.andExpect(jsonPath("$._embedded.notifications[0].message").isNotEmpty());
        }
    }

    private void seedBadge(String type, int threshold, boolean active) {
        Badge badge = new Badge();
        badge.setName(badgeName);
        badge.setRequirementType(type);
        badge.setRequirementValue(threshold);
        badge.setIsActive(active);
        badges.save(badge);
    }

    private void changeAvailability(boolean active) throws Exception {
        authenticate("admin");
        sendJson(patch(badge().getUri()), Map.of("isActive", active))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive").value(active));
    }

    private Badge badge() {
        return badges.findByName(badgeName).getFirst();
    }

    private User user(String alias) {
        String username = "admin".equals(alias) ? alias : participation.fixtureUsername(alias);
        return users.findByUsername(username).orElseThrow();
    }

    private void authenticate(String actor) {
        if ("anonymous".equals(actor)) {
            authentication.iMNotLoggedIn();
        } else {
            authentication.iLoginAsWithPassword(user(actor).getUsername(), "password");
        }
    }

    private ResultActions sendJson(MockHttpServletRequestBuilder request, Map<String, ?> payload) throws Exception {
        return steps.mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON)
                .content(steps.mapper.writeValueAsString(payload))
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @After(value = "@US-EST-26", order = 10001)
    public void removeBadgeFixtures() {
        for (Badge badge : badges.findByName(badgeName)) {
            jdbc.update("DELETE FROM user_badge WHERE badge_id = ?", badge.getId());
            jdbc.update("DELETE FROM audit_entry WHERE target = ?", badge.getUri());
            badges.delete(badge);
        }
    }
}
