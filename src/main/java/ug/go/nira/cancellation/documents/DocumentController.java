package ug.go.nira.cancellation.documents;

import java.io.*;
import java.security.*;
import java.util.*;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import ug.go.nira.cancellation.cases.*;
import ug.go.nira.cancellation.common.ApiException;
import ug.go.nira.cancellation.security.*;

@RestController
@RequestMapping("/api/v1/documents")
public class DocumentController {
    private record DocRow(UUID id, UUID caseId, String docType, String fileName, String contentType, String objectKey, String state, String uploadedBy) {}

    private final JdbcClient jdbc; private final ObjectStore store; private final RefData refs; private final ActorResolver actors; private final CaseService cases;
    public DocumentController(JdbcClient jdbc, ObjectStore store, RefData refs, ActorResolver actors, CaseService cases) { this.jdbc = jdbc; this.store = store; this.refs = refs; this.actors = actors; this.cases = cases; }

    @PostMapping
    Map<String, Object> upload(@RequestParam("file") MultipartFile file, @RequestParam("docType") String docType) throws IOException, NoSuchAlgorithmException {
        Actor actor = actors.current();
        if (!refs.isActive("DOC_REQUIREMENT", docType)) throw ApiException.invalid("VALIDATION", "Unknown document category " + docType);
        if (file.isEmpty()) throw ApiException.invalid("VALIDATION", "The file is empty");
        long maxBytes = refs.integer("UPLOAD_MAX_MB", 10) * 1024L * 1024L;
        if (file.getSize() > maxBytes) throw ApiException.invalid("FILE_TOO_LARGE", "The file is larger than " + refs.integer("UPLOAD_MAX_MB", 10) + " MB");
        String name = Optional.ofNullable(file.getOriginalFilename()).orElse("document").replaceAll("[^A-Za-z0-9._\\- ]", "_");
        if (name.length() > 200) name = name.substring(name.length() - 200);
        String ext = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "";
        Set<String> allowed = new HashSet<>(Arrays.asList(refs.setting("UPLOAD_ALLOWED_TYPES", "pdf,jpg,png").toLowerCase(Locale.ROOT).split("\\s*,\\s*")));
        if (ext.equals("jpeg")) ext = "jpg";
        if (!allowed.contains(ext)) throw ApiException.invalid("FILE_TYPE", "Allowed file types: " + String.join(", ", allowed));
        byte[] head = new byte[8];
        try (InputStream in = file.getInputStream()) { int n = in.readNBytes(head, 0, 8); if (n < 4) throw ApiException.invalid("FILE_TYPE", "Unreadable file"); }
        boolean ok = switch (ext) {
            case "pdf" -> head[0] == '%' && head[1] == 'P' && head[2] == 'D' && head[3] == 'F';
            case "png" -> (head[0] & 0xFF) == 0x89 && head[1] == 'P' && head[2] == 'N' && head[3] == 'G';
            case "jpg" -> (head[0] & 0xFF) == 0xFF && (head[1] & 0xFF) == 0xD8;
            default -> false;
        };
        if (!ok) throw ApiException.invalid("FILE_TYPE", "The file content does not match its type");
        UUID id = UUID.randomUUID();
        String key = id.toString().substring(0, 2) + "/" + id;
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new java.security.DigestInputStream(file.getInputStream(), md)) { store.put(key, in); }
        String sha = HexFormat.of().formatHex(md.digest());
        jdbc.sql("INSERT INTO cs_document(id, doc_type, file_name, content_type, size_bytes, object_key, checksum_sha256, uploaded_by) VALUES (:id,:t,:n,:ct,:sz,:k,:sha,:by)")
                .param("id", id).param("t", docType).param("n", name).param("ct", contentTypeFor(ext)).param("sz", file.getSize()).param("k", key).param("sha", sha).param("by", actor.id()).update();
        return Map.of("id", id, "docType", docType, "fileName", name, "sizeBytes", file.getSize());
    }

    @GetMapping("/{id}/content")
    ResponseEntity<InputStreamResource> download(@PathVariable UUID id) throws IOException {
        Actor actor = actors.current();
        DocRow d = jdbc.sql("SELECT id, case_id, doc_type, file_name, content_type, object_key, state, uploaded_by FROM cs_document WHERE id=:id AND state <> 'DELETED'").param("id", id)
                .query(DocRow.class).optional().orElseThrow(() -> ApiException.notFound("Document"));
        if (d.caseId() == null) { if (!d.uploadedBy().equals(actor.id())) throw ApiException.notFound("Document"); }
        else {
            CaseRow row = jdbc.sql("SELECT * FROM cs_case WHERE id=:id").param("id", d.caseId()).query(CaseRow.class).single();
            if (!cases.canView(actor, row)) throw ApiException.notFound("Document");
        }
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(d.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(d.fileName()).build().toString())
                .header("X-Content-Type-Options", "nosniff").header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new InputStreamResource(store.get(d.objectKey())));
    }

    private static String contentTypeFor(String ext) { return switch (ext) { case "pdf" -> "application/pdf"; case "png" -> "image/png"; default -> "image/jpeg"; }; }
}
