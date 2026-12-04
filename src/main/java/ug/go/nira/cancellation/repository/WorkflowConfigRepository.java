package ug.go.nira.cancellation.repository;

import java.util.*;
import org.springframework.data.jpa.repository.*;
import ug.go.nira.cancellation.domain.WorkflowConfigEntity;

public interface WorkflowConfigRepository extends JpaRepository<WorkflowConfigEntity, Integer> {
    Optional<WorkflowConfigEntity> findByState(String state);
    List<WorkflowConfigEntity> findAllByOrderByVersionDesc();

    @Query("select coalesce(max(w.version), 0) + 1 from WorkflowConfigEntity w")
    int nextVersion();
}
