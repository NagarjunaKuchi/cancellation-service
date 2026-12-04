package ug.go.nira.cancellation.domain;

import java.io.Serializable;
import java.util.UUID;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @EqualsAndHashCode
public class StageRecordKey implements Serializable {
    private UUID caseId;
    private int seq;
}
