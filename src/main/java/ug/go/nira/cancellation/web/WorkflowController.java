package ug.go.nira.cancellation.web;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import ug.go.nira.cancellation.dto.Dtos.*;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.security.CurrentActor;
import ug.go.nira.cancellation.service.ReferenceDataService;
import ug.go.nira.cancellation.service.WorkflowAdminService;
import ug.go.nira.cancellation.workflow.WorkflowDef;
import ug.go.nira.cancellation.workflow.WorkflowValidator;

/** Workflow configuration and reference data. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
class WorkflowController {
    private final WorkflowAdminService admin;
    private final ReferenceDataService refs;

    @GetMapping("/workflow")
    WorkflowDef activeWorkflow(@CurrentActor Actor actor) { return admin.activeDefinition(); }

    @GetMapping("/admin/workflow/versions")
    List<VersionInfo> versions(@CurrentActor Actor actor) { return admin.versions(actor); }

    @PostMapping("/admin/workflow/validate")
    WorkflowValidator.Result validate(@CurrentActor Actor actor, @RequestBody WorkflowDef definition) { return admin.validate(actor, definition); }

    @PostMapping("/admin/workflow/drafts")
    DraftResult saveDraft(@CurrentActor Actor actor, @RequestBody WorkflowDef definition, @RequestParam(required = false) String comment) {
        return admin.saveDraft(actor, definition, comment);
    }

    @PostMapping("/admin/workflow/{version}/publish")
    PublishResult publish(@CurrentActor Actor actor, @PathVariable int version) { return admin.publish(actor, version); }

    @PostMapping("/admin/workflow/{version}/copy-to-draft")
    DraftResult copyToDraft(@CurrentActor Actor actor, @PathVariable int version) { return admin.copyToDraft(actor, version); }

    @GetMapping("/ref-data/{type}")
    List<RefItem> refData(@CurrentActor Actor actor, @PathVariable String type) { return refs.list(type); }

    @PutMapping("/admin/ref-data/{type}/{code}")
    void upsertRefData(@CurrentActor Actor actor, @PathVariable String type, @PathVariable String code, @RequestBody RefItemUpdate body) {
        refs.upsert(actor, type, code, body);
    }
}
