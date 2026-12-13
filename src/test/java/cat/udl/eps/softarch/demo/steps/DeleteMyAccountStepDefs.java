package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Leaderboard;
import cat.udl.eps.softarch.demo.domain.Subject;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.LeaderboardRepository;
import cat.udl.eps.softarch.demo.repository.SubjectRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-EST-48: self-service account deletion with anonymization of what must survive. */
public class DeleteMyAccountStepDefs {
    private final StepDefs steps;
    private final UserRepository users;
    private final SubjectRepository subjects;
    private final LeaderboardRepository leaderboards;
    private final JdbcTemplate jdbc;

    // Original email and id of each account, to check what remains once its username has changed
    private final Map<String, Long> accountIds = new HashMap<>();
    private final Map<String, String> accountEmails = new HashMap<>();

    public DeleteMyAccountStepDefs(StepDefs steps, UserRepository users, SubjectRepository subjects,
                                   LeaderboardRepository leaderboards, JdbcTemplate jdbc) {
        this.steps = steps;
        this.users = users;
        this.subjects = subjects;
        this.leaderboards = leaderboards;
        this.jdbc = jdbc;
    }

    @Given("{string} has a subject leaderboard entry of {int} points in {string}")
    public void leaderboardEntry(String username, int score, String subjectName) {
        Leaderboard entry = new Leaderboard();
        entry.setUser(users.findByUsername(username).orElseThrow());
        entry.setSubject(subject(subjectName));
        entry.setLeaderboardType(Leaderboard.LeaderboardType.SUBJECT);
        entry.setScore(score);
        entry.setRank(1);
        entry.setCalculatedAt(Instant.now());
        leaderboards.save(entry);
    }

    @When("I delete my account confirming the password {string}")
    public void deleteMyAccount(String password) throws Exception {
        remember(AuthenticationStepDefs.currentUsername);
        steps.result = steps.mockMvc.perform(post("/account-deletions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(steps.mapper.writeValueAsString(Map.of("password", password)))
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @When("I try to delete the user {string} directly")
    public void deleteUserDirectly(String username) throws Exception {
        remember(username);
        steps.result = steps.mockMvc.perform(delete("/users/{id}", accountIds.get(username))
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @Then("the account {string} can no longer log in")
    public void cannotLogIn(String username) throws Exception {
        steps.mockMvc.perform(get("/identity").with(httpBasic(username, "password")))
                .andExpect(status().isUnauthorized());
        steps.mockMvc.perform(get("/identity").with(httpBasic(accountEmails.get(username), "password")))
                .andExpect(status().isUnauthorized());
    }

    @Then("the account {string} can still log in with password {string}")
    public void canLogIn(String username, String password) throws Exception {
        steps.mockMvc.perform(get("/identity").with(httpBasic(username, password)))
                .andExpect(status().isOk());
    }

    @Then("no personal data of the deleted account {string} remains")
    public void noPersonalData(String username) {
        Map<String, Object> row = jdbc.queryForMap("""
                SELECT username, email, full_name, bio, profile_picture, birth_date, deleted_at
                FROM demo_user WHERE id = ?""", accountIds.get(username));
        assertAll(
                () -> assertFalse(users.existsByUsername(username), "The username is released"),
                () -> assertFalse(users.existsByEmail(accountEmails.get(username)), "The email is erased"),
                () -> assertEquals("deleted-user-" + accountIds.get(username), row.get("username")),
                () -> assertNull(row.get("full_name")),
                () -> assertNull(row.get("bio")),
                () -> assertNull(row.get("profile_picture")),
                () -> assertNull(row.get("birth_date")),
                () -> assertNotNull(row.get("deleted_at"), "The account is marked as deleted"));
    }

    @Then("the subject leaderboard of {string} shows {string} with score {int}")
    public void subjectLeaderboardShows(String subjectName, String name, int score) throws Exception {
        steps.mockMvc.perform(get("/leaderboards/search/findBySubjectOrderByRankAsc")
                        .param("subject", subject(subjectName).getUri())
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded.leaderboards.length()").value(1))
                .andExpect(jsonPath("$._embedded.leaderboards[0].username").value(name))
                .andExpect(jsonPath("$._embedded.leaderboards[0].score").value(score));
    }

    @Then("the test {string} is private and its author is shown as {string}")
    public void privateTestByDeletedUser(String title, String author) throws Exception {
        Long id = jdbc.queryForObject("SELECT id FROM test WHERE title = ?", Long.class, title);
        assertFalse(jdbc.queryForObject("SELECT is_public FROM test WHERE id = ?", Boolean.class, id));
        steps.mockMvc.perform(get("/tests/{id}", id).param("projection", "testDetail")
                        .accept(MediaType.APPLICATION_JSON)
                        .with(httpBasic("admin", "password")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authorName").value(author));
    }

    @After("@US-EST-48")
    public void cleanup() {
        jdbc.update("DELETE FROM leaderboard WHERE subject_id IN (SELECT id FROM subject WHERE name = 'Erasure Maths')");
        String erasureTests = "SELECT id FROM test WHERE title LIKE 'Erasure %'";
        jdbc.update("DELETE FROM answer_attempt WHERE attempt_id IN (SELECT id FROM test_attempt WHERE test_id IN ("
                + erasureTests + "))");
        jdbc.update("DELETE FROM test_attempt WHERE test_id IN (" + erasureTests + ")");
        jdbc.update("DELETE FROM answer_option WHERE question_id IN (SELECT id FROM question WHERE test_id IN ("
                + erasureTests + "))");
        jdbc.update("DELETE FROM question WHERE test_id IN (" + erasureTests + ")");
        jdbc.update("DELETE FROM test WHERE title LIKE 'Erasure %'");
        jdbc.update("DELETE FROM demo_user WHERE deleted_at IS NOT NULL");
        users.findByUsername("leaving").ifPresent(user -> {
            user.setRole(User.Role.STUDENT);
            users.save(user);
        });
    }

    private void remember(String username) {
        users.findByUsername(username).ifPresent(user -> {
            accountIds.put(username, user.getId());
            accountEmails.put(username, user.getEmail());
        });
    }

    private Subject subject(String name) {
        return subjects.findByName(name).getFirst();
    }
}
