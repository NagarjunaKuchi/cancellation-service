package ug.go.nira.cancellation.repository;

import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import ug.go.nira.cancellation.domain.*;

public interface StageRecordRepository extends JpaRepository<StageRecordEntity, StageRecordKey> {
    /** A stage whose timer has elapsed. */
    record DueTimer(UUID caseId, String stageCode, int workflowVersion) {}

    List<StageRecordEntity> findByCaseIdOrderBySeq(UUID caseId);
    List<StageRecordEntity> findByCaseIdAndStateAndStageCodeIn(UUID caseId, String state, Collection<String> stageCodes);
    List<StageRecordEntity> findByCaseIdAndState(UUID caseId, String state);
    Optional<StageRecordEntity> findFirstByCaseIdAndStateAndStageCode(UUID caseId, String state, String stageCode);
    Optional<StageRecordEntity> findFirstByCaseIdAndStageCodeOrderBySeqDesc(UUID caseId, String stageCode);

    @Query("select coalesce(max(s.seq), 0) + 1 from StageRecordEntity s where s.caseId = :caseId")
    int nextSeq(@Param("caseId") UUID caseId);

    @Query("select min(s.dueAt) from StageRecordEntity s where s.caseId = :caseId and s.state = 'OPEN' and s.dueAt is not null")
    Optional<OffsetDateTime> earliestOpenDue(@Param("caseId") UUID caseId);

    @Query("""
            select new ug.go.nira.cancellation.repository.StageRecordRepository$DueTimer(s.caseId, s.stageCode, c.workflowVersion)
              from StageRecordEntity s, CaseEntity c
             where c.id = s.caseId and s.state = 'OPEN' and s.dueAt is not null and s.dueAt <= :now and c.closedAt is null
             order by s.dueAt""")
    List<DueTimer> findDue(@Param("now") OffsetDateTime now, Pageable page);
}
