package ug.go.nira.cancellation.cases;

import jakarta.validation.constraints.NotBlank;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import ug.go.nira.cancellation.security.*;

@RestController
@RequestMapping("/api/v1")
public class CaseController {
    public record ActionBody(@NotBlank String action, Long expectedVersion, String comment, Map<String, Object> data, List<UUID> documentIds) {}
    public record Me(String id, String name, Set<String> roles) {}

    private final CaseService cases;
    private final ActionEngine engine;
    private final ActorResolver actors;

    public CaseController(CaseService cases, ActionEngine engine, ActorResolver actors) { this.cases = cases; this.engine = engine; this.actors = actors; }

    @GetMapping("/me")
    Me me() { Actor a = actors.current(); return new Me(a.id(), a.name(), a.roles()); }

    @PostMapping("/cases")
    ResponseEntity<Map<String, Object>> create(@RequestBody CaseService.CreateCaseRequest body,
                                               @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        if (key != null && !key.matches("[A-Za-z0-9\\-_]{8,100}")) throw ug.go.nira.cancellation.common.ApiException.invalid("VALIDATION", "Idempotency-Key must be 8-100 URL-safe characters");
        CaseRow r = cases.create(body, key, actors.current());
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("applicationId", r.applicationId(), "status", r.status(), "version", r.version()));
    }

    @GetMapping("/cases")
    List<CaseService.CaseListItem> search(@RequestParam("q") String q) { return cases.search(q, actors.current()); }

    @GetMapping("/cases/{appId}")
    CaseService.CaseDetail detail(@PathVariable String appId) { return cases.detail(appId, actors.current()); }

    @PostMapping("/cases/{appId}/actions")
    Map<String, Object> act(@PathVariable String appId, @RequestBody ActionBody body) {
        Actor actor = actors.current();
        CaseRow row = cases.byApplicationId(appId);
        if (!cases.canView(actor, row)) throw ug.go.nira.cancellation.common.ApiException.notFound("Case");
        CaseRow r = engine.execute(row.id(), body.action(), body.expectedVersion(), actor, new ActionEngine.ActionRequest(body.comment(), body.data(), body.documentIds()));
        return Map.of("applicationId", r.applicationId(), "status", r.status(), "version", r.version());
    }

    @GetMapping("/queues")
    List<CaseService.QueueSummary> queues() { return cases.queues(actors.current()); }

    @GetMapping("/queues/{code}/cases")
    CaseService.Page<CaseService.CaseListItem> queue(@PathVariable String code, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return cases.queueCases(code, actors.current(), page, size);
    }
}
