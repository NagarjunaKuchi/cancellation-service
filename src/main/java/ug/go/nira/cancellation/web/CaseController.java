package ug.go.nira.cancellation.web;

import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import ug.go.nira.cancellation.dto.Dtos.*;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.security.CurrentActor;
import ug.go.nira.cancellation.service.CaseService;
import ug.go.nira.cancellation.service.QueueService;

/** HTTP only: bind the request, call a service, return the result. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
class CaseController {
    private final CaseService cases;
    private final QueueService queues;

    @GetMapping("/me")
    Me me(@CurrentActor Actor actor) { return new Me(actor.id(), actor.name(), actor.roles()); }

    @PostMapping("/cases")
    ResponseEntity<CaseOutcome> create(@CurrentActor Actor actor, @RequestBody CreateCaseRequest body,
                                       @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cases.create(actor, body, idempotencyKey));
    }

    @GetMapping("/cases")
    List<CaseListItem> search(@CurrentActor Actor actor, @RequestParam("q") String q) { return cases.search(actor, q); }

    @GetMapping("/cases/{applicationId}")
    CaseDetail detail(@CurrentActor Actor actor, @PathVariable String applicationId) { return cases.detail(actor, applicationId); }

    @PostMapping("/cases/{applicationId}/actions")
    CaseOutcome act(@CurrentActor Actor actor, @PathVariable String applicationId, @Valid @RequestBody ActionCommand body) {
        return cases.act(actor, applicationId, body);
    }

    @GetMapping("/queues")
    List<QueueSummary> queues(@CurrentActor Actor actor) { return queues.queues(actor); }

    @GetMapping("/queues/{code}/cases")
    PageDto<CaseListItem> queue(@CurrentActor Actor actor, @PathVariable String code,
                                @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
                                @RequestParam(required = false) String q, @RequestParam(required = false) String reason,
                                @RequestParam(required = false) String status) {
        return queues.cases(actor, code, page, size, q, reason, status);
    }

    @GetMapping("/queues/{code}/statuses")
    List<String> queueStatuses(@CurrentActor Actor actor, @PathVariable String code) { return queues.statuses(actor, code); }
}
