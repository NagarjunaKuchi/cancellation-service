package ug.go.nira.cancellation.domain;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Current state of a case. History lives in {@link CaseEventEntity}. */
@Entity @Table(name = "cs_case") @Getter @Setter @NoArgsConstructor
public class CaseEntity {
    @Id private UUID id;
    private String applicationId;
    private String idType;
    private String idValue;
    private LocalDate dateOfBirth;
    private String status;
    private int workflowVersion;
    private String reasonCode;
    private String reasonComment;
    private String requestingEntity;
    private String requestingEntityOther;
    private String reporterId;
    private String reporterName;
    private String contactEmail;
    private String contactCountryCode;
    private String contactPhone;
    private String assignedToId;
    private String assignedToName;
    private String assignedToRole;
    private OffsetDateTime assignedAt;
    private OffsetDateTime stageDueAt;
    /** The Legal Officer who owns the case; district and other referrals return to this user. */
    private String ownerId;
    private String ownerName;
    private String ownerRole;
    @JdbcTypeCode(SqlTypes.JSON) private String attrs = "{}";
    private OffsetDateTime closedAt;
    private String idempotencyKey;
    @Version private Long version;
    private OffsetDateTime createdAt;
    private String createdBy;
    private String createdByName;
    private OffsetDateTime updatedAt;
    private String updatedBy;

    @PrePersist void prePersist() {
        OffsetDateTime now = OffsetDateTime.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = createdAt;
    }
}
