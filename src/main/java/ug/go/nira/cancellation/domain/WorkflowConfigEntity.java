package ug.go.nira.cancellation.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A versioned workflow definition. Published versions are never modified. */
@Entity @Table(name = "cs_workflow_config") @Getter @Setter @NoArgsConstructor
public class WorkflowConfigEntity {
    public static final String DRAFT = "DRAFT", ACTIVE = "ACTIVE", RETIRED = "RETIRED";
    @Id private Integer version;
    @JdbcTypeCode(SqlTypes.JSON) private String definition;
    private String state;
    private String comment;
    private OffsetDateTime createdAt;
    private String createdBy;
    private OffsetDateTime activatedAt;

    @PrePersist void prePersist() {
        OffsetDateTime now = OffsetDateTime.now();
        if (createdAt == null) createdAt = now;
    }
}
