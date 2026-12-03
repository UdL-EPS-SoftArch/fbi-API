package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Leaderboard;
import cat.udl.eps.softarch.demo.domain.LeaderboardPeriod;
import cat.udl.eps.softarch.demo.repository.LeaderboardPeriodRepository;
import cat.udl.eps.softarch.demo.repository.LeaderboardRepository;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class GlobalLeaderboardParticipationStepDefs {
    private record RankingRow(String username, int rank, int score) {}

    private final StepDefs steps;
    private final SubjectLeaderboardParticipationStepDefs participation;
    private final LeaderboardRepository entries;
    private final LeaderboardPeriodRepository periods;
    private final List<Leaderboard> archivedEntries = new ArrayList<>();
    private LeaderboardPeriod closedPeriod;
    private LeaderboardPeriod newPeriod;

    public GlobalLeaderboardParticipationStepDefs(StepDefs steps,
            SubjectLeaderboardParticipationStepDefs participation, LeaderboardRepository entries,
            LeaderboardPeriodRepository periods) {
        this.steps = steps;
        this.participation = participation;
        this.entries = entries;
        this.periods = periods;
    }

    @When("a new leaderboard period has started after those results")
    public void startNewPeriod() {
        LeaderboardPeriod active = periods.findByEndsAtIsNull().orElseThrow();
        Set<String> participants = Set.of(participation.fixtureUsername("student"), participation.fixtureUsername("rival"));
        Instant boundary = Instant.now();
        active.setEndsAt(boundary);
        closedPeriod = periods.save(active);
        for (Leaderboard entry : entries.listAllForRecalculation()) {
            if (participants.contains(entry.getUser().getUsername())) {
                entry.setPeriod(closedPeriod);
                archivedEntries.add(entries.save(entry));
            }
        }
        LeaderboardPeriod next = new LeaderboardPeriod();
        next.setStartsAt(boundary);
        newPeriod = periods.save(next);
    }

    @Then("the current global ranking for participation contains")
    public void currentRanking(DataTable table) throws Exception {
        assertRanking(table, null);
    }

    @Then("the closed global ranking for participation contains")
    public void closedRanking(DataTable table) throws Exception {
        assertRanking(table, closedPeriod.getId());
    }

    private void assertRanking(DataTable table, Long periodId) throws Exception {
        MockHttpServletRequestBuilder request = get("/leaderboards/search/findByLeaderboardTypeOrderByRankAsc")
                .param("type", "GLOBAL").param("projection", "leaderboardSummary")
                .param("page", "0").param("size", "10")
                .accept(MediaType.APPLICATION_JSON);
        if (periodId != null) {
            request.param("period", periodId.toString());
        }
        String response = steps.mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode ranking = steps.mapper.readTree(response);

        List<RankingRow> expected = table.asMaps().stream().map(row -> new RankingRow(
                participation.fixtureUsername(row.get("student")),
                Integer.parseInt(row.get("rank")), Integer.parseInt(row.get("score")))).toList();
        List<RankingRow> actual = new ArrayList<>();
        for (JsonNode entry : ranking.path("_embedded").path("leaderboards")) {
            actual.add(new RankingRow(entry.path("username").asString(),
                    entry.path("rank").asInt(-1), entry.path("score").asInt(-1)));
        }
        assertEquals(expected, actual, "Global leaderboard rows in rank order");
        assertEquals(expected.size(), ranking.path("page").path("totalElements").asInt(-1));
    }

    @After(value = "@US-EST-06", order = 10001)
    public void restorePeriodBeforeRemovingParticipants() {
        if (closedPeriod == null) {
            return;
        }
        entries.deleteAll(archivedEntries);
        if (newPeriod != null) {
            periods.delete(newPeriod);
        }
        closedPeriod.setEndsAt(null);
        periods.save(closedPeriod);
    }
}
