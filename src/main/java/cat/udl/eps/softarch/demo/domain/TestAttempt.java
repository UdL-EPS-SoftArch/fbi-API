package cat.udl.eps.softarch.demo.domain;

import com.fasterxml.jackson.annotation.JsonIdentityReference;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import tools.jackson.databind.annotation.JsonSerialize;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

@Entity
@Data
@EqualsAndHashCode(callSuper = true)
public class TestAttempt extends UriEntity<Long> {

    public enum AttemptType {
        REGULAR, VALIDATION
    }

    public enum Status {
        IN_PROGRESS, SUBMITTED, ABANDONED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne
    @JsonIdentityReference(alwaysAsId = true)
    private Test test;

    private Long testVersion;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public Long getTestVersion() {
        if (testVersion == null && test != null && test.getTestType() == Test.TestType.OFFICIAL) {
            return Test.INITIAL_CONTENT_VERSION;
        }
        return testVersion;
    }

    @ManyToOne
    @JsonIdentityReference(alwaysAsId = true)
    private User user;

    @NotNull
    @Enumerated(EnumType.STRING)
    private AttemptType attemptType = AttemptType.REGULAR;

    @NotNull
    @Enumerated(EnumType.STRING)
    private Status status = Status.IN_PROGRESS;

    // Results are computed by the server, never sent by the client
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Integer score;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    public Integer getMaxScore() {
        if (status != Status.SUBMITTED || !Boolean.TRUE.equals(gradingSnapshotRecorded)) {
            return null;
        }
        return gradingQuestions.stream()
                .filter(question -> !question.isAnnulled())
                .map(AttemptQuestion::getQuestionScore)
                .filter(Objects::nonNull)
                .mapToInt(Integer::intValue)
                .sum();
    }

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Integer attemptNumber;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Integer durationSeconds;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Integer correctCount;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Integer incorrectCount;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Integer unansweredCount;

    // The stored value is kept while the test is withdrawn, so that republication restores it
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    @JsonSerialize(using = CountsForLeaderboardSerializer.class)
    private Boolean countsForLeaderboard = false;

    // Null on rows created before official retakes were tracked.
    @JsonIgnore
    private Boolean officialRetake = false;

    public boolean contributesToLeaderboard() {
        return Boolean.TRUE.equals(countsForLeaderboard) && !Boolean.TRUE.equals(officialRetake) && !isWithdrawn();
    }

    /** The test is withdrawn: the results are kept, but they do not count (US-EST-37). */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    public boolean isWithdrawn() {
        return test != null && test.getStatus() == Test.Status.WITHDRAWN;
    }

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    public boolean isPractice() {
        return Boolean.TRUE.equals(officialRetake) || (test != null && test.getTestType() == Test.TestType.CUSTOM);
    }

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    @ElementCollection
    @OrderColumn(name = "question_position")
    private List<Long> questionIds;

    @JsonIgnore
    private Boolean questionOrderRecorded;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    public List<Long> getQuestionIds() {
        return Boolean.TRUE.equals(questionOrderRecorded) ? questionIds : null;
    }

    @JsonIgnore
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "attempt_question_snapshot", joinColumns = @JoinColumn(name = "attempt_id"))
    private java.util.Set<AttemptQuestion> gradingQuestions = new java.util.HashSet<>();

    // Answer options as they were when the attempt started, so the review of a submitted attempt
    // shows what the user took even if the test is edited later (US-EST-44)
    @JsonIgnore
    @ElementCollection
    @CollectionTable(name = "attempt_option_snapshot", joinColumns = @JoinColumn(name = "attempt_id"))
    private java.util.Set<AttemptOption> optionSnapshots = new java.util.HashSet<>();

    @JsonIgnore
    private Boolean gradingSnapshotRecorded;

    @DateTimeFormat
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Instant startedAt;

    @DateTimeFormat
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Instant submittedAt;
}
