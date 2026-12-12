package cat.udl.eps.softarch.demo.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.Data;
import lombok.NoArgsConstructor;

@Embeddable
@Data
@NoArgsConstructor
public class AttemptQuestion {
    private Long questionId;
    private Integer questionScore;
    private Long correctOptionId;
    private Long selectedOptionId;
    private Boolean annulled;
    // Text of the question as it was when the attempt started (null in older attempts)
    @Column(length = 2000)
    private String questionText;

    public AttemptQuestion(Long questionId, Integer questionScore, Long correctOptionId) {
        this.questionId = questionId;
        this.questionScore = questionScore;
        this.correctOptionId = correctOptionId;
    }

    public AttemptQuestion(Long questionId, Integer questionScore, Long correctOptionId, String questionText) {
        this(questionId, questionScore, correctOptionId);
        this.questionText = questionText;
    }

    public boolean isAnnulled() {
        return Boolean.TRUE.equals(annulled);
    }
}
