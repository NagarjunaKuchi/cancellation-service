package ug.go.nira.cancellation.service.impl;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ug.go.nira.cancellation.common.ApiException;
import ug.go.nira.cancellation.common.Json;
import ug.go.nira.cancellation.domain.CaseEntity;
import ug.go.nira.cancellation.dto.Dtos.*;
import ug.go.nira.cancellation.integration.Gateways;
import ug.go.nira.cancellation.repository.CaseEventRepository;
import ug.go.nira.cancellation.repository.CaseRepository;
import ug.go.nira.cancellation.repository.StageRecordRepository;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.service.*;
import ug.go.nira.cancellation.workflow.WorkflowDef;

@Service
@RequiredArgsConstructor
class CaseServiceImpl implements CaseService {
    private final CaseRepository cases;
    private final StageRecordRepository stages;
    private final CaseEventRepository events;
    private final WorkflowService workflows;
    private final ActionService actions;
    private final AssignmentService assignments;
    private final ReferenceDataService refs;
    private final DocumentService documents;
    private final CaseHistoryService history;
    private final OutboxService outbox;
    private final CaseAccessPolicy access;
    private final Gateways.IdentityLookup identity;
    private final Clock clock;

    // ------------------------------------------------------------------ intake

    @Override
    @Transactional
    public CaseOutcome create(Actor actor, CreateCaseRequest r, String idempotencyKey) {
        var active = workflows.active();
        WorkflowDef wf = active.def();
        WorkflowDef.Intake in = wf.intake();
        if (!actor.hasAny(in.roles())) throw ApiException.forbidden("Your role cannot submit a stop-listing");

        if (idempotencyKey != null && !idempotencyKey.matches("[A-Za-z0-9\\-_]{8,100}"))
            throw ApiException.invalid("VALIDATION", "Idempotency-Key must be 8-100 URL-safe characters");
        if (idempotencyKey != null) {
            Optional<CaseEntity> existing = cases.findByIdempotencyKey(idempotencyKey);
            if (existing.isPresent()) {
                if (!existing.get().getReporterId().equals(actor.id())) throw ApiException.conflict("IDEMPOTENCY_KEY_USED", "The idempotency key belongs to another request");
                return CaseMapper.outcome(existing.get());
            }
        }

        String idType = r.idType() == null ? "" : r.idType().trim().toUpperCase(Locale.ROOT);
        String idValue = r.idValue() == null ? "" : r.idValue().trim().toUpperCase(Locale.ROOT);
        validate(r, idType, idValue);

        Gateways.IdentityInfo info = identity.lookup(idType, idValue);
        if (!info.exists()) throw ApiException.invalid("ID_NOT_FOUND", "No such " + idType + " in the national register");
        if ("DECEASED".equals(info.status())) throw ApiException.invalid("ID_DECEASED", "The " + idType + " is registered to a deceased person");
        if (r.dateOfBirth() != null && info.dateOfBirth() != null && !r.dateOfBirth().equals(info.dateOfBirth()) && refs.flag("DOB_MISMATCH_BLOCKS", false))
            throw ApiException.invalid("DOB_MISMATCH", "The date of birth does not match the register");

        List<UUID> docs = r.documentIds() == null ? List.of() : r.documentIds();
        if (in.documentStage() != null) {
            Set<String> have = documents.stagedTypes(docs);
            List<String> missing = refs.mandatoryDocuments(in.documentStage(), idType).stream().filter(n -> !have.contains(n)).toList();
            if (!missing.isEmpty()) throw ApiException.invalid("DOCUMENTS_REQUIRED", "Mandatory documents are missing", missing);
        }

        OffsetDateTime now = OffsetDateTime.now(clock);
        CaseEntity c = new CaseEntity();
        c.setId(UUID.randomUUID());
        c.setApplicationId(cases.nextApplicationId());
        c.setIdType(idType);
        c.setIdValue(idValue);
        c.setDateOfBirth(r.dateOfBirth());
        c.setStatus(in.initialStatus());
        c.setWorkflowVersion(active.version());
        c.setReasonCode(r.reasonCode());
        c.setReasonComment(r.reasonComment());
        c.setRequestingEntity(r.requestingEntity());
        c.setRequestingEntityOther(r.requestingEntityOther());
        c.setReporterId(actor.id());
        c.setReporterName(actor.name());
        c.setContactEmail(r.contactEmail());
        c.setContactCountryCode(r.contactCountryCode());
        c.setContactPhone(r.contactPhone());
        c.setIdempotencyKey(idempotencyKey);
        c.setAttrs(Json.write(Map.of("tncVersion", refs.setting("TNC_VERSION", "unversioned"))));
        c.setCreatedAt(now); c.setCreatedBy(actor.id()); c.setCreatedByName(actor.name()); c.setUpdatedAt(now);

        AssignmentService.Assigned who = assignments.resolve(wf, in.assignee(), null, actor.id(), Map.of());
        if (who != null) {
            c.setAssignedToId(who.id()); c.setAssignedToName(who.name()); c.setAssignedToRole(who.role()); c.setAssignedAt(who.id() == null ? null : now);
            if (who.id() != null && AssignmentService.OWNER_ROLE.equals(who.role())) { c.setOwnerId(who.id()); c.setOwnerName(who.name()); c.setOwnerRole(who.role()); }
        }
        c = cases.saveAndFlush(c);

        documents.attach(c.getId(), docs, 1);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("reasonCode", r.reasonCode());
        details.put("requestingEntity", r.requestingEntity());
        history.record(c.getId(), 1, "SUBMIT", null, in.initialStatus(), actor, r.reasonComment(), details, now);
        if (in.hooks() != null) for (String h : in.hooks())
            outbox.enqueue(c.getId(), "HOOK", Map.of("hook", h, "applicationId", c.getApplicationId(), "status", in.initialStatus()), c.getId() + ":1:HOOK:" + h);
        if (in.notifyEvent() != null)
            outbox.enqueue(c.getId(), "NOTIFY", Map.of("event", in.notifyEvent(), "applicationId", c.getApplicationId()), c.getId() + ":1:NOTIFY:" + in.notifyEvent());

        if (in.autoAction() != null) c = actions.executeSystem(c.getId(), in.autoAction());
        return CaseMapper.outcome(c);
    }

    private void validate(CreateCaseRequest r, String idType, String idValue) {
        List<String> errs = new ArrayList<>();
        if (!idType.equals("NIN") && !idType.equals("AIN")) errs.add("idType: must be NIN or AIN");
        if (idValue.isEmpty() || idValue.length() > 50) errs.add("idValue: required, up to 50 characters");
        if (!refs.isActive("STOPLIST_REASON", r.reasonCode())) errs.add("reasonCode: not a valid reason");
        if (!refs.isActive("REQUESTING_ENTITY", r.requestingEntity())) errs.add("requestingEntity: not a valid entity");
        if ("OTHER".equals(r.requestingEntity()) && (r.requestingEntityOther() == null || r.requestingEntityOther().isBlank())) errs.add("requestingEntityOther: required when entity is Other");
        if ("OTHER".equals(r.reasonCode()) && (r.reasonComment() == null || r.reasonComment().isBlank())) errs.add("reasonComment: required when reason is Other");
        tooLong(errs, "requestingEntityOther", r.requestingEntityOther(), 200);
        tooLong(errs, "contactEmail", r.contactEmail(), 254);
        tooLong(errs, "contactCountryCode", r.contactCountryCode(), 10);
        tooLong(errs, "contactPhone", r.contactPhone(), 30);
        tooLong(errs, "reasonComment", r.reasonComment(), 4000);
        if (r.dateOfBirth() == null && refs.flag("DOB_MANDATORY", false)) errs.add("dateOfBirth: required");
        if (!Boolean.TRUE.equals(r.termsAccepted())) errs.add("termsAccepted: the terms and conditions must be accepted");
        if (!errs.isEmpty()) throw ApiException.invalid("VALIDATION", "Please correct the highlighted fields", errs);
    }

    // ------------------------------------------------------------------ read

    @Override
    @Transactional(readOnly = true)
    public CaseDetail detail(Actor actor, String applicationId) {
        CaseEntity c = cases.findByApplicationId(applicationId).orElseThrow(() -> ApiException.notFound("Case"));
        access.requireView(actor, c);
        var status = workflows.get(c.getWorkflowVersion()).def().status(c.getStatus());
        return new CaseDetail(CaseMapper.header(c), status == null ? c.getStatus() : status.label(),
                stages.findByCaseIdOrderBySeq(c.getId()).stream().map(CaseMapper::stage).toList(),
                events.findByCaseIdOrderByEventSeq(c.getId()).stream().map(CaseMapper::event).toList(),
                documents.attached(c.getId()), actions.availableActions(c, actor));
    }

    @Override
    @Transactional(readOnly = true)
    public List<CaseListItem> search(Actor actor, String query) {
        if (query == null || query.isBlank()) return List.of();
        String key = query.trim().toUpperCase(Locale.ROOT);
        return cases.findByApplicationIdOrIdValue(key, PageRequest.of(0, 50)).stream()
                .filter(c -> access.canView(actor, c)).map(CaseMapper::item).toList();
    }

    // ------------------------------------------------------------------ act

    @Override
    public CaseOutcome act(Actor actor, String applicationId, ActionCommand cmd) {
        // The lookup runs in its own short transaction; the action then re-reads the row under a lock.
        CaseEntity c = cases.findByApplicationId(applicationId).orElseThrow(() -> ApiException.notFound("Case"));
        access.requireView(actor, c);
        return CaseMapper.outcome(actions.execute(c.getId(), cmd.action(), cmd.expectedVersion(), actor,
                new ActionInput(cmd.comment(), cmd.data(), cmd.documentIds())));
    }

    private static void tooLong(List<String> errs, String field, String v, int max) {
        if (v != null && v.length() > max) errs.add(field + ": at most " + max + " characters");
    }
}
