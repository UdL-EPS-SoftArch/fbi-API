package cat.udl.eps.softarch.demo.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.data.rest.core.annotation.RestResource;

@Entity
@Data
@EqualsAndHashCode(callSuper = true)
public class LeaderboardPeriod extends UriEntity<Long> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Instant startsAt;
    private Instant endsAt;

    @JsonIgnore
    private Boolean rankingInputsRecorded;

    // Eligibility and first-attempt selection are frozen at closure along with the rankings.
    @JsonIgnore
    @RestResource(exported = false)
    @ElementCollection
    private List<Long> rankingAttemptIds = new ArrayList<>();
}
