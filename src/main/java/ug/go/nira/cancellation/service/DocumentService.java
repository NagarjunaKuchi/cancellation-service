package ug.go.nira.cancellation.service;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import ug.go.nira.cancellation.domain.CaseEntity;
import ug.go.nira.cancellation.dto.Dtos.*;
import ug.go.nira.cancellation.security.Actor;

public interface DocumentService {
    UploadResult upload(Actor actor, String docType, String originalName, long size, InputStream content) throws IOException;
    DocumentContent download(Actor actor, UUID documentId) throws IOException;
    /** Document categories ("STAGE|CATEGORY") of the given staged documents. */
    Set<String> stagedTypes(Collection<UUID> ids);
    /** Attaches staged documents to a case; fails if any is missing or already attached. */
    void attach(UUID caseId, Collection<UUID> ids, int eventSeq);
    List<DocView> attached(UUID caseId);
}
