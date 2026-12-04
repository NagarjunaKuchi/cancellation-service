package ug.go.nira.cancellation.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Transactional outbox row: an ID-system call or notification to deliver after the case transaction committed. */
@Entity @Table(name = "cs_outbox") @Getter @Setter @NoArgsConstructor
public class OutboxEntity {
    public static final String PENDING = "PENDING", SENT = "SENT", FAILED = "FAILED", DEAD = "DEAD";
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    private UUID caseId;
    private String kind;
    @JdbcTypeCode(SqlTypes.JSON) private String payload;
    private String state = PENDING;
    private int attempts;
    private OffsetDateTime nextAttemptAt;
    private String lastError;
    private String dedupeKey;
    private OffsetDateTime createdAt;
    private OffsetDateTime sentAt;

    @PrePersist void prePersist() {
        OffsetDateTime now = OffsetDateTime.now();
        if (createdAt == null) createdAt = now;
        if (nextAttemptAt == null) nextAttemptAt = now;
    }
}
