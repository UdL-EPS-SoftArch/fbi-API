package cat.udl.eps.softarch.demo.domain;

import com.fasterxml.jackson.annotation.JsonIdentityReference;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.validator.constraints.Length;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;

@Entity
@EntityListeners(AuditingEntityListener.class)
@Data
@EqualsAndHashCode(callSuper = true)
public class Question extends UriEntity<Long> {

    public enum QuestionType {
        SINGLE_CHOICE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Transient
    @EqualsAndHashCode.Exclude
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private OfficialTestEdit officialEdit;

    @NotNull
    @ManyToOne
    @JsonIdentityReference(alwaysAsId = true)
    private Test test;

    @NotBlank
    @Length(max = 2000)
    @Column(length = 2000)
    private String questionText;

    @NotNull
    @Enumerated(EnumType.STRING)
    private QuestionType questionType = QuestionType.SINGLE_CHOICE;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Integer orderIndex;

    @NotNull
    @PositiveOrZero
    private Integer score = 1;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Boolean annulled;

    public boolean isAnnulled() {
        return Boolean.TRUE.equals(annulled);
    }

    /** US-EST-19: a question worth 0 points is shown as "not scored". Derived, not stored. */
    @JsonProperty(value = "scored", access = JsonProperty.Access.READ_ONLY)
    public boolean isScored() {
        return !isAnnulled() && score != null && score > 0;
    }

    @CreatedDate
    @DateTimeFormat
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Instant createdAt;

    @LastModifiedDate
    @DateTimeFormat
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Instant updatedAt;
}
