package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Badge;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BadgeRepository;
import cat.udl.eps.softarch.demo.repository.UserBadgeRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

public class BadgeActivationStepDefs {
    private final StepDefs steps;
    private final SubjectLeaderboardParticipationStepDefs participation;
    private final AuthenticationStepDefs authentication;
    private final BadgeRepository badges;
    private final UserBadgeRepository awards;
    private final UserRepository users;
    private final JdbcTemplate jdbc;
    private final Map<String, Badge> fixtures = new HashMap<>();
    private Long originalAwardId;

    public BadgeActivationStepDefs(StepDefs steps, SubjectLeaderboardParticipationStepDefs participation,
            AuthenticationStepDefs authentication, BadgeRepository badges, UserBadgeRepository awards,
            UserRepository users, JdbcTemplate jdbc) {
        this.steps = steps;
        this.participation = participation;
        this.authentication = authentication;
        this.badges = badges;
        this.awards = awards;
        this.users = users;
        this.jdbc = jdbc;
    }

    @Given("there is an active badge named {string}")
    public void createActiveBadge(String name) {
        Badge badge = new Badge();
        badge.setName(name + " " + UUID.randomUUID());
        badge.setRequirementType("OFFICIAL_TESTS_COMPLETED");
        badge.setRequirementValue(1);
        badge.setIsActive(true);
        fixtures.put(name, badges.save(badge));
    }

    @Given("I log in as the badge student")
    public void loginAsStudent() {
        authentication.iLoginAsWithPassword(participation.fixtureUsername("student"), "password");
    }

    @When("I set the badge {string} isActive to {word}")
    public void changeActivation(String name, String active) throws Exception {
        request(patch(fixtures.get(name).getUri())
                .contentType(MediaType.APPLICATION_JSON)
                .content(steps.mapper.writeValueAsString(Map.of("isActive", Boolean.valueOf(active)))));
    }

    @Then("the badge {string} has isActive {word}")
    public void checkActivation(String name, String active) {
        Badge badge = badges.findById(fixtures.get(name).getId()).orElseThrow();
        assertEquals(Boolean.valueOf(active), badge.getIsActive());
    }

    @Then("the award count for the student's badge {string} is {int}")
    public void checkAwardCount(String name, int count) {
        assertEquals(count, awards.countOwned(student().getId(), fixtures.get(name).getId()));
    }

    @Given("I remember the student's award for the badge {string}")
    public void rememberAward(String name) {
        checkAwardCount(name, 1);
        originalAwardId = jdbc.queryForObject("SELECT id FROM user_badge WHERE user_id = ? AND badge_id = ?",
                Long.class, student().getId(), fixtures.get(name).getId());
    }

    @When("I read the student's earned badges")
    public void readEarnedBadges() throws Exception {
        loginAsStudent();
        request(get("/userBadges/search/findByUser").param("user", student().getUri()));
    }

    @Then("the same award for the badge {string} is listed")
    public void checkOriginalAwardIsListed(String name) throws Exception {
        checkAwardCount(name, 1);
        List<String> awardUris = responseBody().findValuesAsString("uri");
        assertTrue(awardUris.contains("/userBadges/" + originalAwardId), "The original award should remain listed");
    }

    @When("I read the badge requirements as the student")
    public void readRequirements() throws Exception {
        loginAsStudent();
        request(get("/badges/search/findByIsActive").param("isActive", "true"));
    }

    @Then("the requirements include {string} and omit {string}")
    public void checkRequirements(String active, String inactive) throws Exception {
        List<String> names = responseBody().findValuesAsString("name");
        assertTrue(names.contains(fixtures.get(active).getName()), "The active badge should be listed");
        assertFalse(names.contains(fixtures.get(inactive).getName()), "The inactive badge should be omitted");
    }

    @After("@US-ADM-27")
    public void removeBadgeFixtures() {
        for (Badge badge : fixtures.values()) {
            jdbc.update("DELETE FROM user_badge WHERE badge_id = ?", badge.getId());
            jdbc.update("DELETE FROM audit_entry WHERE target IN (?, ?)", badge.getUri(), "PATCH " + badge.getUri());
            badges.deleteById(badge.getId());
        }
    }

    private User student() {
        return users.findByUsername(participation.fixtureUsername("student")).orElseThrow();
    }

    private void request(MockHttpServletRequestBuilder request) throws Exception {
        steps.result = steps.mockMvc.perform(request.accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    private JsonNode responseBody() throws Exception {
        return steps.mapper.readTree(steps.result.andReturn().getResponse().getContentAsString());
    }
}
