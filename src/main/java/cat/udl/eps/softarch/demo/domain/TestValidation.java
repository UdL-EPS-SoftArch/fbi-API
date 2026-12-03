package cat.udl.eps.softarch.demo.domain;

import com.fasterxml.jackson.annotation.JsonIdentityReference;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Entity
@Data
@EqualsAndHashCode(callSuper = true)
public class TestValidation extends UriEntity<Long> {
    @Id
    private Long id;

    @ManyToOne
    @JsonIdentityReference(alwaysAsId = true)
    private Test test;
}
