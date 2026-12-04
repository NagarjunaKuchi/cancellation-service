package ug.go.nira.cancellation.repository;

import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import ug.go.nira.cancellation.domain.CaseEventEntity;

public interface CaseEventRepository extends JpaRepository<CaseEventEntity, Long> {
    List<CaseEventEntity> findByCaseIdOrderByEventSeq(UUID caseId);

    @Query("select coalesce(max(e.eventSeq), 0) + 1 from CaseEventEntity e where e.caseId = :caseId")
    int nextSeq(@Param("caseId") UUID caseId);
}
