package cat.udl.eps.softarch.demo.steps;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cat.udl.eps.softarch.demo.domain.Badge;
import cat.udl.eps.softarch.demo.domain.UserBadge;
import cat.udl.eps.softarch.demo.repository.BadgeRepository;
import cat.udl.eps.softarch.demo.repository.UserBadgeRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.net.URI;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.node.ObjectNode;

public class BadgeConfigurationStepDefs {
    private static final String STUDENT = "demo";
    private static final String COMPLETED_TESTS = "OFFICIAL_TESTS_COMPLETED";
    private static final String DESCRIPTION = "An achievement from official tests";
    private static final String ICON = "/icons/official-achievement.png";
    private static final Instant EARNED_AT = Instant.parse("2025-01-01T10:00:00Z");

    private final StepDefs steps;
    private final AuthenticationStepDefs authentication;
    private final BadgeRepository badges;
    private final UserBadgeRepository awards;
    private final UserRepository users;
    private final JdbcTemplate jdbc;
    private final String badgeName = "US-ADM-26 badge " + UUID.randomUUID();

    private Badge originalBadge;
    private UserBadge originalAward;
    private ObjectNode submittedBadge;
    private String badgePath;

    public BadgeConfigurationStepDefs(StepDefs steps, AuthenticationStepDefs authentication,
                                      BadgeRepository badges, UserBadgeRepository awards,
                                      UserRepository users, JdbcTemplate jdbc) {
        this.steps = steps;
        this.authentication = authentication;
        this.badges = badges;
        this.awards = awards;
        this.users = users;
        this.jdbc = jdbc;
    }

    @Given("a badge is configured for completing one official test")
    public void configureExistingBadge() {
        Badge badge = new Badge();
        badge.setName(badgeName);
        badge.setDescription(DESCRIPTION);
        badge.setIconUrl(ICON);
        badge.setRequirementType(COMPLETED_TESTS);
        badge.setRequirementValue(1);
        originalBadge = badges.save(badge);
        badgePath = originalBadge.getUri();
    }

    @Given("the student has already earned that badge")
    public void createExistingAward() {
        UserBadge award = new UserBadge();
        award.setBadge(originalBadge);
        award.setUser(users.findByUsername(STUDENT).orElseThrow());
        award.setEarnedAt(EARNED_AT);
        originalAward = awards.save(award);
    }

    @When("I create a badge with requirement type {string} and value {string}")
    public void createBadge(String type, String value) throws Exception {
        submittedBadge = configuration(badgeName, DESCRIPTION, ICON, type, value);
        writeBadge(post("/badges"));
    }

    @When("I edit the badge with requirement type {string} and value {string}")
    public void editBadge(String type, String value) throws Exception {
        submittedBadge = configuration(badgeName + " edited", "An updated official-test achievement",
                "/icons/updated-achievement.png", type, value);
        writeBadge(patch(badgePath));
    }

    @When("I view the badge configuration as a student")
    public void viewStudentBadgeList() throws Exception {
        authentication.iLoginAsWithPassword(STUDENT, "password");
        steps.result = read("/badges/search/myProgress");
    }

    @When("I request the available badge requirement types")
    public void requestRequirementTypes() throws Exception {
        steps.result = read("/badge-requirement-types");
    }

    @Then("the response lists only the supported official-test requirement types")
    public void verifyRequirementTypes() throws Exception {
        steps.result.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$", containsInAnyOrder(
                        "OFFICIAL_TESTS_COMPLETED", "PERFECT_SCORES", "OFFICIAL_SCORE_TOTAL")));
    }

    @Then("the created badge has the submitted name, description, icon and requirement")
    public void verifyCreatedConfiguration() throws Exception {
        String location = steps.result.andReturn().getResponse().getHeader(HttpHeaders.LOCATION);
        assertNotNull(location, "The created badge should have a Location header");
        badgePath = URI.create(location).getPath();
        verifyEditedConfiguration();
    }

    @Then("the edited badge has the submitted name, description, icon and requirement")
    public void verifyEditedConfiguration() throws Exception {
        assertConfiguration(submittedBadge);
    }

    @Then("the invalid badge was not created")
    public void verifyBadgeWasNotCreated() {
        assertTrue(badges.findByName(badgeName).isEmpty(), "An invalid badge must not be stored");
    }

    @Then("the badge still has its original configuration")
    public void verifyOriginalConfiguration() throws Exception {
        assertConfiguration(configuration(badgeName, DESCRIPTION, ICON, COMPLETED_TESTS, "1"));
    }

    @Then("the student's badge list shows the new badge as pending")
    public void verifyNewBadgeInStudentList() throws Exception {
        assertListedBadge(false);
    }

    @Then("the student's badge list shows the updated requirement as earned")
    public void verifyEarnedBadgeInStudentList() throws Exception {
        assertListedBadge(true);
    }

    @Then("the student still has the same award and earn date")
    public void verifyOriginalAward() throws Exception {
        var response = read(originalAward.getUri()).andExpect(status().isOk()).andReturn().getResponse();
        var award = steps.mapper.readTree(response.getContentAsString());
        assertEquals(EARNED_AT, Instant.parse(award.path("earnedAt").asString()));
        assertEquals(1L, awards.countOwned(originalAward.getUser().getId(), originalBadge.getId()));
    }

    private ObjectNode configuration(String name, String description, String icon, String type, String value) {
        ObjectNode body = steps.mapper.createObjectNode()
                .put("name", name)
                .put("description", description)
                .put("iconUrl", icon)
                .put("requirementType", type);
        if (!value.equals("missing")) {
            body.set("requirementValue", steps.mapper.readTree(value));
        }
        return body;
    }

    private void writeBadge(MockHttpServletRequestBuilder request) throws Exception {
        steps.result = steps.mockMvc.perform(request
                .contentType(MediaType.APPLICATION_JSON)
                .content(steps.mapper.writeValueAsString(submittedBadge))
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    private ResultActions read(String path) throws Exception {
        return steps.mockMvc.perform(get(path)
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    private void assertConfiguration(ObjectNode expected) throws Exception {
        read(badgePath)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(expected.path("name").asString()))
                .andExpect(jsonPath("$.description").value(expected.path("description").asString()))
                .andExpect(jsonPath("$.iconUrl").value(expected.path("iconUrl").asString()))
                .andExpect(jsonPath("$.requirementType").value(expected.path("requirementType").asString()))
                .andExpect(jsonPath("$.requirementValue").value(expected.path("requirementValue").asInt()));
    }

    private void assertListedBadge(boolean earned) throws Exception {
        String path = "$._embedded.badges[?(@.name == '%s')]".formatted(submittedBadge.path("name").asString());
        steps.result.andExpect(jsonPath(path, hasSize(1)))
                .andExpect(jsonPath(path + "._links.self.href", contains(endsWith(badgePath))))
                .andExpect(jsonPath(path + ".iconUrl", contains(submittedBadge.path("iconUrl").asString())))
                .andExpect(jsonPath(path + ".requirementType", contains(submittedBadge.path("requirementType").asString())))
                .andExpect(jsonPath(path + ".requirementValue", contains(submittedBadge.path("requirementValue").asInt())))
                .andExpect(jsonPath(path + ".earned", contains(earned)));
    }

    @After("@US-ADM-26")
    public void removeFixtures() {
        if (originalAward != null) {
            awards.deleteById(originalAward.getId());
        }
        // Look up both names so even an unexpectedly accepted or partially applied write is cleaned up.
        for (String name : new String[]{badgeName, badgeName + " edited"}) {
            for (Badge badge : badges.findByName(name)) {
                jdbc.update("DELETE FROM audit_entry WHERE target = ?", badge.getUri());
                badges.delete(badge);
            }
        }
    }
}
