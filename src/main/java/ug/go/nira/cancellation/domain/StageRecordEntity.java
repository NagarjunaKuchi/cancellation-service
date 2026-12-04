package ug.go.nira.cancellation.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** One visit to a stage (notice, interview, district review, ...). Stage-specific fields are JSON in {@code data}. */
@Entity @Table(name = "cs_stage_record") @IdClass(StageRecordKey.class) @Getter @Setter @NoArgsConstructor
public class StageRecordEntity {
    @Id private UUID caseId;
    @Id private int seq;
    private String stageCode;
    private String state;
    private String assignedToId;
    private String assignedToName;
    private String assignedToRole;
    private String unitType;
    private String unitCode;
    private OffsetDateTime openedAt;
    private String openedBy;
    private OffsetDateTime dueAt;
    private int extendedCount;
    private String outcome;
    private String comments;
    private OffsetDateTime closedAt;
    private String closedBy;
    @JdbcTypeCode(SqlTypes.JSON) private String data = "{}";

    @PrePersist void prePersist() {
        OffsetDateTime now = OffsetDateTime.now();
        if (openedAt == null) openedAt = now;
    }
}
