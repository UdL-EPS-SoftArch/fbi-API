package cat.udl.eps.softarch.demo.domain;

import com.fasterxml.jackson.annotation.JsonIdentityReference;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.validator.constraints.Length;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;

@Entity
@EntityListeners(AuditingEntityListener.class)
@Data
@EqualsAndHashCode(callSuper = true)
public class Report extends UriEntity<Long> {

    public enum Status {
        PENDING, IN_REVIEW, RESOLVED, DISMISSED
    }

    public static final int MAX_RESOLUTION_COMMENT_LENGTH = 500;
    public static final int MAX_SCREENSHOT_BYTES = 5 * 1024 * 1024;
    // Base64 of the image plus the longest accepted "data:image/...;base64," header
    public static final int MAX_SCREENSHOT_DATA_URI_LENGTH = ((MAX_SCREENSHOT_BYTES + 2) / 3) * 4 + 23;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JsonIdentityReference(alwaysAsId = true)
    private User reporter;

    // Both null for a general platform report, only question null for a test report
    @ManyToOne
    @JsonIdentityReference(alwaysAsId = true)
    private Test test;

    @ManyToOne
    @JsonIdentityReference(alwaysAsId = true)
    private Question question;

    @NotBlank
    private String reason;

    @Length(max = 2000)
    @Column(length = 2000)
    private String description;

    // Platform problems only (US-EST-33): a proposed extension of REPORT, see Context-FBI.md section 4
    @Length(max = 2000)
    @Column(length = 2000)
    private String pageUrl;

    // PNG, JPEG or WebP data URI of up to 5 MB, stored like the profile picture
    @Column(length = MAX_SCREENSHOT_DATA_URI_LENGTH)
    private String screenshot;

    @NotNull
    @Enumerated(EnumType.STRING)
    private Status status = Status.PENDING;

    @ManyToOne
    @JsonIdentityReference(alwaysAsId = true)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private User resolvedBy;

    @CreatedDate
    @DateTimeFormat
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Instant createdAt;

    @DateTimeFormat
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Instant resolvedAt;

    // Why an administrator resolved or dismissed the report (US-ADM-28): a proposed extension of REPORT,
    // see Context-FBI.md section 4. Required when closing, then final.
    @Length(max = MAX_RESOLUTION_COMMENT_LENGTH)
    @Column(length = MAX_RESOLUTION_COMMENT_LENGTH)
    private String resolutionComment;
}
