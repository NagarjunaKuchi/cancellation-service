package ug.go.nira.cancellation.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Document metadata. Content is in the object store under {@code objectKey}. */
@Entity @Table(name = "cs_document") @Getter @Setter @NoArgsConstructor
public class DocumentEntity {
    public static final String STAGED = "STAGED", ATTACHED = "ATTACHED";
    @Id private UUID id;
    private UUID caseId;
    private Integer stageSeq;
    private String docType;
    private String fileName;
    private String contentType;
    private long sizeBytes;
    private String objectKey;
    @JdbcTypeCode(SqlTypes.CHAR) @Column(length = 64) private String checksumSha256;
    private String state = STAGED;
    private String uploadedBy;
    private OffsetDateTime uploadedAt;

    @PrePersist void prePersist() {
        OffsetDateTime now = OffsetDateTime.now();
        if (uploadedAt == null) uploadedAt = now;
    }
}
