package ug.go.nira.cancellation.repository;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import ug.go.nira.cancellation.domain.CaseEntity;

public interface CaseRepository extends JpaRepository<CaseEntity, UUID>, JpaSpecificationExecutor<CaseEntity> {
    Optional<CaseEntity> findByApplicationId(String applicationId);

    /** Open cases that are waiting for an officer of their role (nobody was active when they arrived). */
    @Query("select c.id from CaseEntity c where c.assignedToId is null and c.assignedToRole is not null and c.closedAt is null order by c.updatedAt")
    List<UUID> findWaitingForAssignment(Pageable page);
    Optional<CaseEntity> findByIdempotencyKey(String key);

    /** Same rule as the uq_cs_case_open_id index: one case per identifier until it is closed. */
    boolean existsByIdTypeAndIdValueAndClosedAtIsNull(String idType, String idValue);

    /** Row lock for the duration of the transaction: every state change starts here. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CaseEntity c where c.id = :id")
    Optional<CaseEntity> lockById(@Param("id") UUID id);

    @Query("select c from CaseEntity c where c.applicationId = :key or c.idValue = :key order by c.createdAt desc")
    List<CaseEntity> findByApplicationIdOrIdValue(@Param("key") String key, Pageable page);

    @Query(value = "select cs_next_application_id()", nativeQuery = true)
    String nextApplicationId();
}
