package cat.udl.eps.softarch.demo.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(indexes = @Index(name = "audit_entry_date_idx", columnList = "occurred_at, id"))
@Immutable
@Data
@Setter(AccessLevel.NONE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@EqualsAndHashCode(callSuper = true)
public class AuditEntry extends UriEntity<Long> {
    public enum Action {
        SUBJECT_UPDATED,
        TEST_UPDATED,
        TEST_DELETED,
        TEST_PUBLISHED,
        TEST_WITHDRAWN,
        TEST_MODERATION_WITHDRAWN,
        RANKINGS_RECALCULATED,
        BADGE_CREATED,
        BADGE_UPDATED,
        BADGE_DELETED,
        BADGE_REVOKED,
        REPORT_CLOSED,
        ADMIN_ROLE_GRANTED,
        ADMIN_ROLE_REVOKED,
        ACCOUNT_SUSPENDED,
        ACCOUNT_REACTIVATED,
        LEADERBOARD_CORRECTED,
        LEADERBOARD_PERIOD_CLOSED,
        ACCESS_DENIED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String actor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Action action;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String target;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(nullable = false)
    private String reason;

    public AuditEntry(String actor, Action action, String target, Instant occurredAt, String reason) {
        this.actor = actor;
        this.action = action;
        this.target = target;
        this.occurredAt = occurredAt;
        this.reason = reason;
    }
}
