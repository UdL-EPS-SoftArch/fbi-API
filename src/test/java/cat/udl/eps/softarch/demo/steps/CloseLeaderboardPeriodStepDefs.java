package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Leaderboard;
import cat.udl.eps.softarch.demo.domain.LeaderboardPeriod;
import cat.udl.eps.softarch.demo.repository.LeaderboardPeriodRepository;
import cat.udl.eps.softarch.demo.repository.LeaderboardRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class CloseLeaderboardPeriodStepDefs {
    private static final String PERIODS = "/leaderboardPeriods";
    private static final String CLOSURES = "/leaderboard-period-closures";
    private static final String GLOBAL_RANKING = "/leaderboards/search/findByLeaderboardTypeOrderByRankAsc";
    private static final String SUBJECT_RANKING = "/leaderboards/search/findBySubjectOrderByRankAsc";
    private static final List<String> BOARDS = List.of("Global", "Maths", "History");

    private final StepDefs steps;
    private final SubjectLeaderboardParticipationStepDefs participation;
    private final LeaderboardPeriodRepository periods;
    private final LeaderboardRepository entries;
    private final UserRepository users;
    private final Clock clock;

    private final Set<Long> originalPeriodIds = new HashSet<>();
    private LeaderboardPeriod originalPeriod;
    private LeaderboardPeriod periodBeforeConfirmationFixture;
    private LeaderboardPeriod nextPeriod;
    private LeaderboardPeriod archivedFixture;
    private String archivedEntryUri;
    private List<Integer> concurrentStatuses;
    private Map<String, Ranking> selectedRankings;
    private Map<String, Ranking> originalRankings;

    public CloseLeaderboardPeriodStepDefs(StepDefs steps, SubjectLeaderboardParticipationStepDefs participation,
                                           LeaderboardPeriodRepository periods, LeaderboardRepository entries,
                                           UserRepository users, Clock clock) {
        this.steps = steps;
        this.participation = participation;
        this.periods = periods;
        this.entries = entries;
        this.users = users;
        this.clock = clock;
    }

    @Given("I remember the current leaderboard period")
    public void rememberActivePeriod() {
        originalPeriod = periods.findByEndsAtIsNull().orElseThrow();
        periods.findAll().forEach(period -> originalPeriodIds.add(period.getId()));
    }

    @Given("I remember the current leaderboard period starting at {string}")
    public void rememberDatedActivePeriod(String startsAt) {
        rememberActivePeriod();
        periodBeforeConfirmationFixture = originalPeriod;
        LeaderboardPeriod active = periods.findById(originalPeriod.getId()).orElseThrow();
        active.setStartsAt(Instant.parse(startsAt));
        originalPeriod = periods.save(active);
    }

    Long rememberedPeriodId() {
        return originalPeriod.getId();
    }

    @Given("an older period has a {string} ranking with score {int} for {string}")
    public void prepareOlderRanking(String subject, int score, String student) {
        LeaderboardPeriod period = new LeaderboardPeriod();
        period.setStartsAt(Instant.parse("2024-01-01T00:00:00Z"));
        period.setEndsAt(Instant.parse("2024-06-01T00:00:00Z"));
        archivedFixture = periods.save(period);

        Leaderboard entry = new Leaderboard();
        entry.setPeriod(archivedFixture);
        entry.setLeaderboardType(Leaderboard.LeaderboardType.SUBJECT);
        entry.setSubject(participation.fixtureSubject(subject));
        entry.setUser(users.findByUsername(participation.fixtureUsername(student)).orElseThrow());
        entry.setRank(1);
        entry.setScore(score);
        archivedEntryUri = entries.save(entry).getUri();
    }

    @When("I confirm closure of the remembered leaderboard period")
    public void closePeriod() throws Exception {
        steps.result = sendClosure("true", periodLabel(), AuthenticationStepDefs.authenticate());
    }

    @When("I close that leaderboard period with flag {string} and typed text {string}")
    public void closePeriodWithExplicitConfirmation(String flag, String confirmation) throws Exception {
        steps.result = sendClosure(flag, confirmation, AuthenticationStepDefs.authenticate());
    }

    @When("{string} and {string} concurrently confirm closure of the remembered period")
    public void closeConcurrently(String firstAdmin, String secondAdmin) throws Exception {
        var start = new CyclicBarrier(2);
        var workers = Executors.newFixedThreadPool(2);
        try {
            var first = workers.submit(() -> closeAfterBarrier(start, firstAdmin));
            var second = workers.submit(() -> closeAfterBarrier(start, secondAdmin));
            concurrentStatuses = List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
        } finally {
            workers.shutdownNow();
        }
    }

    @Then("one closure succeeds and the other is rejected as already closed")
    public void expectOneWinner() {
        assertEquals(List.of(201, 409), concurrentStatuses.stream().sorted().toList());
    }

    @When("I try to change the score of the archived leaderboard entry")
    public void editArchivedEntry() throws Exception {
        steps.result = steps.mockMvc.perform(patch(archivedEntryUri)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .content("{\"period\":null,\"score\":99}")
                .with(AuthenticationStepDefs.authenticate()));
    }

    private int closeAfterBarrier(CyclicBarrier start, String admin) throws Exception {
        start.await(5, TimeUnit.SECONDS);
        return sendClosure("true", periodLabel(), httpBasic(admin, "password")).andReturn().getResponse().getStatus();
    }

    private String periodLabel() {
        return originalPeriod.getStartsAt() == null ? "Periodo inicial" : originalPeriod.getStartsAt().toString();
    }

    private ResultActions sendClosure(String flag, String confirmation, RequestPostProcessor authentication)
            throws Exception {
        var body = steps.mapper.createObjectNode().put("periodId", originalPeriod.getId());
        if (!flag.isEmpty()) {
            body.put("confirmed", Boolean.parseBoolean(flag));
        }
        if (!confirmation.isEmpty()) {
            body.put("confirmation", confirmation);
        }
        return steps.mockMvc.perform(post(CLOSURES)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .content(steps.mapper.writeValueAsString(body))
                .with(authentication));
    }

    @When("I list the leaderboard periods for closure")
    public void listPeriods() throws Exception {
        steps.result = steps.mockMvc.perform(get(PERIODS)
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @When("I read the {word} rankings for period closure")
    public void readRankings(String selection) throws Exception {
        Long periodId = switch (selection) {
            case "current" -> null;
            case "closed" -> originalPeriod.getId();
            case "new" -> nextPeriod.getId();
            default -> throw new IllegalArgumentException("Unexpected period selection: " + selection);
        };
        selectedRankings = new LinkedHashMap<>();
        selectedRankings.put("Global", readRanking(get(GLOBAL_RANKING).queryParam("type", "GLOBAL"), periodId));
        selectedRankings.put("Maths", readSubjectRanking("Maths", periodId));
        selectedRankings.put("History", readSubjectRanking("History", periodId));
    }

    @When("I select that older period in the {string} leaderboard")
    public void selectOlderSubjectPeriod(String subject) throws Exception {
        selectedRankings = Map.of(subject, readSubjectRanking(subject, archivedFixture.getId()));
    }

    @Then("the selected subject leaderboard contains only {string} in position {int} with score {int}")
    public void expectSubjectRank(String student, int rank, int score) {
        Ranking expected = new Ranking(List.of(new RankingRow(participation.fixtureUsername(student), rank, score)), 1);
        assertEquals(List.of(expected), List.copyOf(selectedRankings.values()));
    }

    @Then("the rankings for period closure contain")
    public void expectRankings(DataTable table) {
        Map<String, List<RankingRow>> expected = new LinkedHashMap<>();
        BOARDS.forEach(board -> expected.put(board, new ArrayList<>()));
        for (Map<String, String> row : table.asMaps()) {
            expected.get(row.get("leaderboard")).add(new RankingRow(
                    participation.fixtureUsername(row.get("student")),
                    Integer.parseInt(row.get("rank")), Integer.parseInt(row.get("score"))));
        }
        expected.forEach((board, rows) -> assertEquals(new Ranking(rows, rows.size()), selectedRankings.get(board), board));
    }

    @Then("I remember those rankings for period closure")
    public void rememberRankings() {
        originalRankings = Map.copyOf(selectedRankings);
    }

    @Then("the rankings match those saved before closure")
    public void expectHistoricalRankings() {
        assertEquals(originalRankings, selectedRankings);
    }

    @Then("all rankings for period closure are empty")
    public void expectEmptyRankings() {
        selectedRankings.forEach((board, ranking) -> assertEquals(new Ranking(List.of(), 0), ranking, board));
    }

    @Then("exactly one new active leaderboard period starts when the remembered period ends")
    public void expectPeriodBoundary() {
        nextPeriod = periods.findByEndsAtIsNull().orElseThrow();
        assertNotEquals(originalPeriod.getId(), nextPeriod.getId(), "The active period should change");
        LeaderboardPeriod closed = periods.findById(originalPeriod.getId()).orElseThrow();
        assertNotNull(closed.getEndsAt(), "Closed period end");
        assertEquals(originalPeriod.getStartsAt(), closed.getStartsAt(), "The closed period keeps its start");
        assertEquals(closed.getEndsAt(), nextPeriod.getStartsAt(), "The periods share a boundary");
        assertEquals(originalPeriodIds.size() + 1L, periods.count(), "Exactly one new period is stored");
    }

    @Then("the closed and new active periods are available in the period list")
    public void expectAvailablePeriods() throws Exception {
        var response = steps.result.andExpect(status().isOk()).andReturn().getResponse();
        var periodList = steps.mapper.readTree(response.getContentAsString()).path("_embedded").path("leaderboardPeriods");
        JsonNode closed = findPeriodResource(periodList, originalPeriod.getUri());
        JsonNode next = findPeriodResource(periodList, nextPeriod.getUri());
        assertEquals(nextPeriod.getStartsAt(), Instant.parse(closed.path("endsAt").asString()));
        assertEquals(nextPeriod.getStartsAt(), Instant.parse(next.path("startsAt").asString()));
        assertFalse(next.hasNonNull("endsAt"), "The next period is open");
    }

    @Then("the remembered leaderboard period is still active")
    public void expectOriginalStillActive() {
        assertEquals(originalPeriod.getId(), periods.findByEndsAtIsNull().orElseThrow().getId());
        assertEquals(originalPeriodIds.size(), periods.count());
    }

    @Then("the new leaderboard period is still active")
    public void expectNextStillActive() {
        assertEquals(nextPeriod.getId(), periods.findByEndsAtIsNull().orElseThrow().getId());
        assertEquals(originalPeriodIds.size() + 1L, periods.count());
    }

    @Then("the remembered period closure is recorded by {string}")
    public void expectClosureAudit(String actor) throws Exception {
        assertEquals(actor, findClosureAudit().path("actor").asString());
    }

    @Then("the remembered period closure has a single successful audit entry")
    public void expectOneClosureAudit() throws Exception {
        findClosureAudit();
    }

    private JsonNode findClosureAudit() throws Exception {
        var response = steps.result.andExpect(status().isOk()).andReturn().getResponse();
        var audit = steps.mapper.readTree(response.getContentAsString()).path("_embedded").path("auditEntries");
        var closures = audit.valueStream()
                .filter(row -> "LEADERBOARD_PERIOD_CLOSED".equals(row.path("action").asString()))
                .filter(row -> originalPeriod.getUri().equals(row.path("target").asString()))
                .toList();
        assertEquals(1, closures.size(), "Successful closure entries for this period");
        JsonNode closure = closures.getFirst();
        assertEquals(clock.instant(), Instant.parse(closure.path("occurredAt").asString()), "Audit timestamp");
        assertFalse(closure.path("reason").asString("").isBlank(), "Audit reason");
        return closure;
    }

    @After(value = "@US-ADM-03 or @US-ADM-17 or @US-ADM-18 or @US-EST-49", order = 9999)
    public void restorePeriodsAfterRemovingFixtures() {
        if (originalPeriod == null) {
            return;
        }
        List<Long> created = new ArrayList<>();
        periods.findAll().forEach(period -> {
            if (!originalPeriodIds.contains(period.getId())) {
                created.add(period.getId());
            }
        });
        periods.deleteAllById(created);
        LeaderboardPeriod restored = periods.findById(originalPeriod.getId()).orElseThrow();
        if (restored.getEndsAt() != null || periodBeforeConfirmationFixture != null) {
            restored.setEndsAt(null);
            if (periodBeforeConfirmationFixture != null) {
                restored.setStartsAt(periodBeforeConfirmationFixture.getStartsAt());
                restored.setRankingInputsRecorded(periodBeforeConfirmationFixture.getRankingInputsRecorded());
            }
            periods.save(restored);
        }
    }

    private Ranking readSubjectRanking(String subject, Long periodId) throws Exception {
        return readRanking(get(SUBJECT_RANKING).queryParam("subject", participation.fixtureSubject(subject).getUri()),
                periodId);
    }

    private Ranking readRanking(MockHttpServletRequestBuilder request, Long periodId) throws Exception {
        request.queryParam("projection", "leaderboardSummary").queryParam("size", "10");
        if (periodId != null) {
            request.queryParam("period", periodId.toString());
        }
        var response = steps.mockMvc.perform(request.accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andExpect(status().isOk()).andReturn().getResponse();
        JsonNode document = steps.mapper.readTree(response.getContentAsString());
        List<RankingRow> rows = document.path("_embedded").path("leaderboards").valueStream()
                .map(row -> new RankingRow(row.path("username").asString(), row.path("rank").asInt(-1),
                        row.path("score").asInt(-1)))
                .toList();
        return new Ranking(rows, document.path("page").path("totalElements").asInt(-1));
    }

    private JsonNode findPeriodResource(JsonNode periods, String path) {
        return periods.valueStream()
                .filter(period -> path.equals(URI.create(period.path("_links").path("self").path("href").asString()).getPath()))
                .findFirst().orElseThrow(() -> new AssertionError("Missing period resource: " + path));
    }

    private record RankingRow(String username, int rank, int score) {}

    private record Ranking(List<RankingRow> rows, int total) {}
}
