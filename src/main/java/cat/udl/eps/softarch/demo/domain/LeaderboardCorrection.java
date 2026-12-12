package cat.udl.eps.softarch.demo.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Transient;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

@Entity
@Data
@EqualsAndHashCode(callSuper = true)
public class LeaderboardCorrection extends UriEntity<Long> {
    public enum Mode { REGRADE, ANNUL }
    public enum State { PREVIEWED, APPLIED, CANCELLED }

    public record AttemptImpact(Long attemptId, Integer scoreBefore, int scoreAfter) {}

    public record Impact(String username, Integer scoreBefore, Integer scoreAfter,
                         Integer globalRankBefore, Integer globalRankAfter,
                         Integer subjectRankBefore, Integer subjectRankAfter, List<AttemptImpact> attempts) {}

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Long id;

    // Retain the identifiers even if a test or question is subsequently removed.
    @Column(nullable = false)
    private Long testId;
    @Column(nullable = false)
    private Long questionId;
    @Column(nullable = false)
    private Long periodId;
    private Long correctOptionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Mode mode;

    @Enumerated(EnumType.STRING)
    @JsonIgnore
    @Column(nullable = false)
    private State state = State.PREVIEWED;

    @JsonIgnore
    @Column(nullable = false, length = 64)
    private String fingerprint;

    @Transient
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String confirmation;

    @Transient
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private List<Impact> changes;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    public int getAffectedStudents() {
        return changes == null ? 0 : changes.size();
    }
}
