package ug.go.nira.cancellation.domain;

import java.io.Serializable;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @EqualsAndHashCode
public class RefDataKey implements Serializable {
    private String type;
    private String code;
}
