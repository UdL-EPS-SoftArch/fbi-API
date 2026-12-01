package cat.udl.eps.softarch.demo.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** An answer option as it was when an attempt started (see TestAttempt.optionSnapshots). */
@Embeddable
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AttemptOption {
    private Long questionId;
    private Long optionId;
    @Column(length = 2000)
    private String optionText;
    private Integer orderIndex;
}
