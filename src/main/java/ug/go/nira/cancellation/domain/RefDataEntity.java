package ug.go.nira.cancellation.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** All master data and settings: one row per (type, code). */
@Entity @Table(name = "cs_ref_data") @IdClass(RefDataKey.class) @Getter @Setter @NoArgsConstructor
public class RefDataEntity {
    @Id private String type;
    @Id private String code;
    private String label;
    private boolean active = true;
    private int sortOrder;
    @JdbcTypeCode(SqlTypes.JSON) private String meta = "{}";
    private OffsetDateTime updatedAt;
    private String updatedBy;

    @PrePersist void prePersist() {
        OffsetDateTime now = OffsetDateTime.now();
        if (updatedAt == null) updatedAt = now;
    }
}
