package ug.go.nira.cancellation.web;

import java.io.IOException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import ug.go.nira.cancellation.dto.Dtos.*;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.security.CurrentActor;
import ug.go.nira.cancellation.service.DocumentService;

@RestController
@RequestMapping("/api/v1/documents")
@RequiredArgsConstructor
class DocumentController {
    private final DocumentService documents;

    @PostMapping
    UploadResult upload(@CurrentActor Actor actor, @RequestParam("file") MultipartFile file, @RequestParam("docType") String docType) throws IOException {
        return documents.upload(actor, docType, file.getOriginalFilename(), file.getSize(), file.getInputStream());
    }

    @GetMapping("/{id}/content")
    ResponseEntity<InputStreamResource> download(@CurrentActor Actor actor, @PathVariable UUID id) throws IOException {
        DocumentContent d = documents.download(actor, id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(d.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(d.fileName()).build().toString())
                .header("X-Content-Type-Options", "nosniff").header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new InputStreamResource(d.stream()));
    }
}
