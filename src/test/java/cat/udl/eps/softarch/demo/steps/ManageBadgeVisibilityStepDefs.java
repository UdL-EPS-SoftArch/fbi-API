package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.After;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/** US-EST-41: manage the visibility of my earned badges. */
public class ManageBadgeVisibilityStepDefs {

    private static final List<String> USERS = List.of("badge-owner", "badge-onlooker");

    private final StepDefs steps;
    private final ViewMyBadgesStepDefs myBadges;
    private final UserRepository userRepository;

    public ManageBadgeVisibilityStepDefs(StepDefs steps, ViewMyBadgesStepDefs myBadges,
                                         UserRepository userRepository) {
        this.steps = steps;
        this.myBadges = myBadges;
        this.userRepository = userRepository;
    }

    @When("I hide my badge {string}")
    public void hideMyBadge(String name) throws Exception {
        setVisibility(name, false);
    }

    @When("I show my badge {string}")
    public void showMyBadge(String name) throws Exception {
        setVisibility(name, true);
    }

    @When("I try to hide the badge {string} of {string}")
    public void tryToHideBadgeOf(String name, String owner) throws Exception {
        assertEquals(owner, myBadges.awardOf(name).getUser().getUsername());
        setVisibility(name, false);
    }

    @When("I list the earned badges of {string}")
    public void listEarnedBadgesOf(String username) throws Exception {
        steps.result = steps.mockMvc.perform(get("/userBadges/search/findByUser")
                .param("user", userRepository.findByUsername(username).orElseThrow().getUri())
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @Then("the earned badge list is empty")
    public void earnedBadgeListIsEmpty() throws Exception {
        assertEquals(200, steps.result.andReturn().getResponse().getStatus());
        JsonNode body = steps.mapper.readTree(steps.result.andReturn().getResponse().getContentAsString());
        assertEquals(0, body.path("_embedded").path("userBadges").size(), "Another user's badges are listed");
    }

    @Then("the public profile shows no badges")
    public void publicProfileShowsNoBadges() throws Exception {
        steps.result.andExpect(jsonPath("$.badges").doesNotExist());
    }

    // The users are kept between scenarios, so a private profile is made public again
    @After("@US-EST-41")
    public void restoreProfiles() {
        for (String username : USERS) {
            userRepository.findByUsername(username).ifPresent(user -> {
                user.setProfilePublic(true);
                userRepository.save(user);
            });
        }
    }

    private void setVisibility(String name, boolean visible) throws Exception {
        steps.result = steps.mockMvc.perform(patch("/userBadges/" + myBadges.awardOf(name).getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"isVisible\":" + visible + "}")
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }
}
