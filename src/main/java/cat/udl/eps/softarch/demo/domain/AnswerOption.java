package cat.udl.eps.softarch.demo.domain;

import com.fasterxml.jackson.annotation.JsonIdentityReference;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.validator.constraints.Length;

@Entity
@Data
@EqualsAndHashCode(callSuper = true)
public class AnswerOption extends UriEntity<Long> {

    public static final int MAX_PER_QUESTION = 6;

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
    private Question question;

    @NotBlank
    @Length(max = 2000)
    @Column(length = 2000)
    private String optionText;

    // Never returned by the API, so the correct option is not revealed before submitting
    @NotNull
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private Boolean isCorrect = false;

    private Integer orderIndex;
}
