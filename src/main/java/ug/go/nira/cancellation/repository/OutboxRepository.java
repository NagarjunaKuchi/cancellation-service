package ug.go.nira.cancellation.repository;

import java.util.List;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import ug.go.nira.cancellation.domain.OutboxEntity;

public interface OutboxRepository extends JpaRepository<OutboxEntity, Long> {
    /** Claims a batch for this transaction; rows locked by another pod are skipped. */
    @Query(value = """
            select * from cs_outbox where state in ('PENDING','FAILED') and next_attempt_at <= now()
             order by id limit :batch for update skip locked""", nativeQuery = true)
    List<OutboxEntity> claimDue(@Param("batch") int batch);

    @Modifying
    @Query(value = "insert into cs_outbox(case_id, kind, payload, dedupe_key) values (:caseId, :kind, cast(:payload as jsonb), :key) on conflict (dedupe_key) do nothing", nativeQuery = true)
    void enqueue(@Param("caseId") java.util.UUID caseId, @Param("kind") String kind, @Param("payload") String payload, @Param("key") String key);

    long countByState(String state);
}
