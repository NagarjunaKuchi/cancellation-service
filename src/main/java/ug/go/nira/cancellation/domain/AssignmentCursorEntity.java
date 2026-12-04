package ug.go.nira.cancellation.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Round-robin position per assignment pool. */
@Entity @Table(name = "cs_assignment_cursor") @Getter @Setter @NoArgsConstructor
public class AssignmentCursorEntity {
    @Id private String poolKey;
    private String lastUserId;
    private OffsetDateTime updatedAt;

    @PrePersist void prePersist() {
        OffsetDateTime now = OffsetDateTime.now();
        if (updatedAt == null) updatedAt = now;
    }
}
