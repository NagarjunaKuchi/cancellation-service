package ug.go.nira.cancellation.service.impl;

import java.io.*;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ug.go.nira.cancellation.common.ApiException;
import ug.go.nira.cancellation.domain.CaseEntity;
import ug.go.nira.cancellation.domain.DocumentEntity;
import ug.go.nira.cancellation.dto.Dtos.*;
import ug.go.nira.cancellation.repository.CaseRepository;
import ug.go.nira.cancellation.repository.DocumentRepository;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.service.CaseAccessPolicy;
import ug.go.nira.cancellation.service.DocumentService;
import ug.go.nira.cancellation.service.ReferenceDataService;
import ug.go.nira.cancellation.storage.ObjectStore;

@Service
@RequiredArgsConstructor
class DocumentServiceImpl implements DocumentService {
    private final DocumentRepository documents;
    private final CaseRepository cases;
    private final ObjectStore store;
    private final ReferenceDataService refs;
    private final CaseAccessPolicy access;
    private final Clock clock;
    private static final String STAGED_PREFIX = "staged/";

    @Override
    @Transactional
    public UploadResult upload(Actor actor, String docType, String originalName, long size, InputStream content) throws IOException {
        if (!refs.isActive("DOC_REQUIREMENT", docType)) throw ApiException.invalid("VALIDATION", "Unknown document category " + docType);
        if (size <= 0) throw ApiException.invalid("VALIDATION", "The file is empty");
        int maxMb = refs.integer("UPLOAD_MAX_MB", 10);
        if (size > maxMb * 1024L * 1024L) throw ApiException.invalid("FILE_TOO_LARGE", "The file is larger than " + maxMb + " MB");

        String name = Optional.ofNullable(originalName).orElse("document").replaceAll("[^A-Za-z0-9._\\- ]", "_");
        if (name.length() > 200) name = name.substring(name.length() - 200);
        String ext = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "";
        if (ext.equals("jpeg")) ext = "jpg";
        Set<String> allowed = new HashSet<>(Arrays.asList(refs.setting("UPLOAD_ALLOWED_TYPES", "pdf,jpg,png").toLowerCase(Locale.ROOT).split("\\s*,\\s*")));
        if (!allowed.contains(ext)) throw ApiException.invalid("FILE_TYPE", "Allowed file types: " + String.join(", ", allowed));

        BufferedInputStream in = new BufferedInputStream(content);
        in.mark(16);
        byte[] head = new byte[8];
        int n = in.readNBytes(head, 0, 8);
        in.reset();
        if (n < 4) throw ApiException.invalid("FILE_TYPE", "Unreadable file");
        boolean signatureOk = switch (ext) {
            case "pdf" -> head[0] == '%' && head[1] == 'P' && head[2] == 'D' && head[3] == 'F';
            case "png" -> (head[0] & 0xFF) == 0x89 && head[1] == 'P' && head[2] == 'N' && head[3] == 'G';
            case "jpg" -> (head[0] & 0xFF) == 0xFF && (head[1] & 0xFF) == 0xD8;
            default -> false;
        };
        if (!signatureOk) throw ApiException.invalid("FILE_TYPE", "The file content does not match its type");

        UUID id = UUID.randomUUID();
        String key = STAGED_PREFIX + id;     // moved to cases/<case uuid>/<document uuid> when the case exists
        MessageDigest md;
        try { md = MessageDigest.getInstance("SHA-256"); } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
        try (InputStream digesting = new DigestInputStream(in, md)) { store.put(key, digesting); }

        DocumentEntity d = new DocumentEntity();
        d.setId(id);
        d.setDocType(docType);
        d.setFileName(name);
        d.setContentType(contentTypeFor(ext));
        d.setSizeBytes(size);
        d.setObjectKey(key);
        d.setChecksumSha256(HexFormat.of().formatHex(md.digest()));
        d.setState(DocumentEntity.STAGED);
        d.setUploadedBy(actor.id());
        d.setUploadedAt(OffsetDateTime.now(clock));
        documents.save(d);
        return new UploadResult(id, docType, name, size);
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentContent download(Actor actor, UUID documentId) throws IOException {
        DocumentEntity d = documents.findById(documentId).filter(x -> !"DELETED".equals(x.getState())).orElseThrow(() -> ApiException.notFound("Document"));
        if (d.getCaseId() == null) {
            if (!actor.id().equals(d.getUploadedBy())) throw ApiException.notFound("Document");
        } else {
            CaseEntity c = cases.findById(d.getCaseId()).orElseThrow(() -> ApiException.notFound("Document"));
            if (!access.canView(actor, c)) throw ApiException.notFound("Document");
        }
        return new DocumentContent(d.getFileName(), d.getContentType(), store.get(d.getObjectKey()));
    }

    @Override
    @Transactional(readOnly = true)
    public Set<String> stagedTypes(Collection<UUID> ids) {
        if (ids == null || ids.isEmpty()) return Set.of();
        Set<String> types = new HashSet<>();
        documents.findByIdInAndState(ids, DocumentEntity.STAGED).forEach(d -> types.add(d.getDocType()));
        return types;
    }

    @Override
    @Transactional
    public void attach(UUID caseId, Collection<UUID> ids, int eventSeq) {
        if (ids == null || ids.isEmpty()) return;
        Set<UUID> wanted = new HashSet<>(ids);
        List<DocumentEntity> found = documents.findByIdInAndState(wanted, DocumentEntity.STAGED);
        if (found.size() != wanted.size()) throw ApiException.invalid("DOCUMENT_NOT_AVAILABLE", "One or more documents were not found or are already attached");
        for (DocumentEntity d : found) {
            if (d.getObjectKey().startsWith(STAGED_PREFIX)) {
                String finalKey = "cases/" + caseId + "/" + d.getId();
                try { store.move(d.getObjectKey(), finalKey); }
                catch (IOException e) { throw new UncheckedIOException("Could not file the document under its case", e); }
                d.setObjectKey(finalKey);
            }
            d.setState(DocumentEntity.ATTACHED); d.setCaseId(caseId); d.setStageSeq(eventSeq);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<DocView> attached(UUID caseId) {
        return documents.findByCaseIdAndStateOrderByUploadedAt(caseId, DocumentEntity.ATTACHED).stream().map(CaseMapper::document).toList();
    }

    private static String contentTypeFor(String ext) {
        return switch (ext) { case "pdf" -> "application/pdf"; case "png" -> "image/png"; default -> "image/jpeg"; };
    }
}
