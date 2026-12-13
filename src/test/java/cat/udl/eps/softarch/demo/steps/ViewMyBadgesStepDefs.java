package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Badge;
import cat.udl.eps.softarch.demo.domain.UserBadge;
import cat.udl.eps.softarch.demo.repository.BadgeRepository;
import cat.udl.eps.softarch.demo.repository.UserBadgeRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** US-EST-27: view my badges. */
public class ViewMyBadgesStepDefs {

    private final StepDefs steps;
    private final UserRepository userRepository;
    private final BadgeRepository badgeRepository;
    private final UserBadgeRepository userBadgeRepository;
    private final Map<String, Badge> badges = new LinkedHashMap<>();
    private final List<UserBadge> awards = new ArrayList<>();

    public ViewMyBadgesStepDefs(StepDefs steps, UserRepository userRepository, BadgeRepository badgeRepository,
                                UserBadgeRepository userBadgeRepository) {
        this.steps = steps;
        this.userRepository = userRepository;
        this.badgeRepository = badgeRepository;
        this.userBadgeRepository = userBadgeRepository;
    }

    @Given("{string} earned the badge {string} with icon {string} on {string}")
    public void earnedBadge(String username, String name, String icon, String date) {
        Badge badge = new Badge();
        badge.setName(name);
        badge.setIconUrl(icon);
        // A threshold nobody reaches, so the badge is never awarded by other scenarios meanwhile
        badge.setRequirementType("OFFICIAL_TESTS_COMPLETED");
        badge.setRequirementValue(1_000_000);
        badge = badgeRepository.save(badge);
        badges.put(name, badge);

        UserBadge award = new UserBadge();
        award.setUser(userRepository.findByUsername(username).orElseThrow());
        award.setBadge(badge);
        award.setEarnedAt(LocalDate.parse(date).atStartOfDay().toInstant(ZoneOffset.UTC));
        awards.add(userBadgeRepository.save(award));
    }

    /** The award of the badge created in this scenario, for other badge steps (US-EST-41). */
    UserBadge awardOf(String name) {
        Badge badge = badges.get(name);
        return awards.stream().filter(award -> award.getBadge().getId().equals(badge.getId()))
                .findFirst().orElseThrow();
    }

    @Given("the badge {string} is deactivated")
    public void deactivate(String name) {
        Badge badge = badges.get(name);
        badge.setIsActive(false);
        badges.put(name, badgeRepository.save(badge));
    }

    @When("I open my badges")
    public void openMyBadges() throws Exception {
        steps.result = steps.mockMvc.perform(get("/userBadges/search/findMine")
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @When("I open the badge requirements")
    public void openRequirements() throws Exception {
        steps.result = steps.mockMvc.perform(get("/badges/search/myProgress")
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @Then("my badges in order are")
    public void myBadgesInOrder(DataTable table) throws Exception {
        List<JsonNode> rows = rows();
        List<Map<String, String>> expected = table.asMaps();
        assertEquals(expected.size(), rows.size(), "Unexpected number of badges");
        for (int i = 0; i < rows.size(); i++) {
            JsonNode row = rows.get(i);
            // Only the columns the table gives are compared
            for (Map.Entry<String, String> cell : expected.get(i).entrySet()) {
                String want = cell.getValue();
                switch (cell.getKey()) {
                    case "badge" -> assertEquals(want, row.path("name").asString());
                    case "icon" -> assertEquals(want, row.path("iconUrl").asString());
                    case "earned on" -> assertTrue(row.path("earnedAt").asString().startsWith(want),
                            "Earned on " + row.path("earnedAt").asString());
                    case "active" -> assertEquals(Boolean.parseBoolean(want), row.path("badgeActive").asBoolean());
                    case "visible" -> assertEquals(Boolean.parseBoolean(want), row.path("isVisible").asBoolean());
                    default -> throw new IllegalArgumentException("Unknown column " + cell.getKey());
                }
            }
        }
    }

    @Then("my badges list is empty")
    public void myBadgesListIsEmpty() throws Exception {
        assertTrue(rows().isEmpty(), "Expected no badges");
    }

    @After("@US-EST-27")
    public void cleanup() {
        userBadgeRepository.deleteAll(awards);
        badgeRepository.deleteAll(badges.values());
    }

    private List<JsonNode> rows() throws Exception {
        assertEquals(200, steps.result.andReturn().getResponse().getStatus());
        JsonNode body = steps.mapper.readTree(steps.result.andReturn().getResponse().getContentAsString());
        List<JsonNode> rows = new ArrayList<>();
        body.path("_embedded").path("userBadges").forEach(rows::add);
        return rows;
    }
}
