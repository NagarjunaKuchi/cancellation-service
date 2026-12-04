package ug.go.nira.cancellation.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Append-only history and audit record (a database trigger rejects UPDATE and DELETE). */
@Entity @Table(name = "cs_case_event") @Immutable @Getter @Setter @NoArgsConstructor
public class CaseEventEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    private UUID caseId;
    private int eventSeq;
    private String action;
    private String fromStatus;
    private String toStatus;
    private String actorId;
    private String actorName;
    private String actorRole;
    private String comment;
    @JdbcTypeCode(SqlTypes.JSON) private String details = "{}";
    private String correlationId;
    private OffsetDateTime at;

    @PrePersist void prePersist() {
        OffsetDateTime now = OffsetDateTime.now();
        if (at == null) at = now;
    }
}
