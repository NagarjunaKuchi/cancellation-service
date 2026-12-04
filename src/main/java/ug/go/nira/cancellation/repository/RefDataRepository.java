package ug.go.nira.cancellation.repository;

import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import ug.go.nira.cancellation.domain.*;

public interface RefDataRepository extends JpaRepository<RefDataEntity, RefDataKey> {
    List<RefDataEntity> findByTypeAndActiveTrueOrderBySortOrderAscLabelAsc(String type);
    Optional<RefDataEntity> findByTypeAndCode(String type, String code);
    boolean existsByTypeAndCodeAndActiveTrue(String type, String code);

    @Query("select distinct r.type from RefDataEntity r")
    Set<String> findTypes();

    /** Mandatory document categories ("STAGE|CATEGORY") for a stage and id type. */
    @Query(value = """
            select code from cs_ref_data where type = 'DOC_REQUIREMENT' and active and meta->>'stage' = :stage
               and cast(meta->>'mandatory' as boolean) and coalesce(meta->>'appliesTo', 'ALL') in ('ALL', :idType)""", nativeQuery = true)
    List<String> findMandatoryDocumentCodes(@Param("stage") String stage, @Param("idType") String idType);

    @Query(value = "select distinct split_part(code, '|', 1) from cs_ref_data where type = 'NOTIFICATION_TEMPLATE' and active", nativeQuery = true)
    Set<String> findNotificationEvents();
}
