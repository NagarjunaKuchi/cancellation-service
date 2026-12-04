package ug.go.nira.cancellation.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import ug.go.nira.cancellation.domain.AssignmentCursorEntity;

public interface AssignmentCursorRepository extends JpaRepository<AssignmentCursorEntity, String> {
    @Modifying
    @Query(value = "insert into cs_assignment_cursor(pool_key, updated_at) values (:key, now()) on conflict do nothing", nativeQuery = true)
    void createIfAbsent(@Param("key") String key);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from AssignmentCursorEntity c where c.poolKey = :key")
    Optional<AssignmentCursorEntity> lockByKey(@Param("key") String key);
}
