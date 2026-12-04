package ug.go.nira.cancellation.repository;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import ug.go.nira.cancellation.domain.DocumentEntity;

public interface DocumentRepository extends JpaRepository<DocumentEntity, UUID> {
    List<DocumentEntity> findByIdInAndState(Collection<UUID> ids, String state);
    List<DocumentEntity> findByCaseIdAndStateOrderByUploadedAt(UUID caseId, String state);
}
