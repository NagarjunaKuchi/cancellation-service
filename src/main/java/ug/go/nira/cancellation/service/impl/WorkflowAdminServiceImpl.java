package ug.go.nira.cancellation.service.impl;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ug.go.nira.cancellation.common.ApiException;
import ug.go.nira.cancellation.common.Json;
import ug.go.nira.cancellation.domain.WorkflowConfigEntity;
import ug.go.nira.cancellation.dto.Dtos.*;
import ug.go.nira.cancellation.repository.WorkflowConfigRepository;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.service.ReferenceDataService;
import ug.go.nira.cancellation.service.WorkflowAdminService;
import ug.go.nira.cancellation.service.WorkflowService;
import ug.go.nira.cancellation.workflow.WorkflowDef;
import ug.go.nira.cancellation.workflow.WorkflowJson;
import ug.go.nira.cancellation.workflow.WorkflowValidator;

/** validate -> save draft -> publish. Published versions are immutable; running cases keep the version they started on. */
@Service
@RequiredArgsConstructor
class WorkflowAdminServiceImpl implements WorkflowAdminService {
    private final WorkflowConfigRepository repository;
    private final WorkflowService workflows;
    private final ReferenceDataService refs;
    private final Clock clock;

    @Override public WorkflowDef activeDefinition() { return workflows.active().def(); }

    @Override
    @Transactional(readOnly = true)
    public List<VersionInfo> versions(Actor actor) {
        requireAdmin(actor);
        return repository.findAllByOrderByVersionDesc().stream()
                .map(w -> new VersionInfo(w.getVersion(), w.getState(), w.getComment(), w.getCreatedBy(), w.getCreatedAt(), w.getActivatedAt())).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public WorkflowValidator.Result validate(Actor actor, WorkflowDef def) {
        requireAdmin(actor);
        return WorkflowValidator.validate(def, refs.types(), refs.notificationEvents());
    }

    @Override
    @Transactional
    public DraftResult saveDraft(Actor actor, WorkflowDef def, String comment) {
        requireAdmin(actor);
        var r = WorkflowValidator.validate(def, refs.types(), refs.notificationEvents());
        if (!r.ok()) throw ApiException.invalid("INVALID_WORKFLOW", "The workflow definition has errors", r.errors());
        return new DraftResult(newDraft(actor, Json.write(def), comment), r.warnings());
    }

    @Override
    @Transactional
    public PublishResult publish(Actor actor, int version) {
        requireAdmin(actor);
        WorkflowConfigEntity target = repository.findById(version).orElseThrow(() -> ApiException.notFound("Version"));
        if (!WorkflowConfigEntity.DRAFT.equals(target.getState()))
            throw ApiException.conflict("NOT_A_DRAFT", "Only a draft can be published; to roll back, publish a new draft copied from an older version");
        var r = WorkflowValidator.validate(WorkflowJson.parse(target.getDefinition()), refs.types(), refs.notificationEvents());
        if (!r.ok()) throw ApiException.invalid("INVALID_WORKFLOW", "The workflow definition has errors", r.errors());
        // retire first and flush: the unique partial index allows only one ACTIVE row
        repository.findByState(WorkflowConfigEntity.ACTIVE).ifPresent(a -> a.setState(WorkflowConfigEntity.RETIRED));
        repository.flush();
        target.setState(WorkflowConfigEntity.ACTIVE);
        target.setActivatedAt(OffsetDateTime.now(clock));
        repository.flush();
        workflows.refreshActive();
        return new PublishResult(version, r.warnings());
    }

    @Override
    @Transactional
    public DraftResult copyToDraft(Actor actor, int version) {
        requireAdmin(actor);
        WorkflowConfigEntity src = repository.findById(version).orElseThrow(() -> ApiException.notFound("Version"));
        return new DraftResult(newDraft(actor, src.getDefinition(), "Copy of v" + version), List.of());
    }

    private int newDraft(Actor actor, String definitionJson, String comment) {
        WorkflowConfigEntity w = new WorkflowConfigEntity();
        w.setVersion(repository.nextVersion());
        w.setDefinition(definitionJson);
        w.setState(WorkflowConfigEntity.DRAFT);
        w.setComment(comment);
        w.setCreatedBy(actor.id());
        w.setCreatedAt(OffsetDateTime.now(clock));
        repository.save(w);
        return w.getVersion();
    }

    private static void requireAdmin(Actor actor) {
        if (!actor.has("SYSTEM_ADMIN")) throw ApiException.forbidden("Administrator role required");
    }
}
