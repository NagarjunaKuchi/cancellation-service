package ug.go.nira.cancellation.service.impl;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ug.go.nira.cancellation.common.ApiException;
import ug.go.nira.cancellation.common.Json;
import ug.go.nira.cancellation.domain.CaseEntity;
import ug.go.nira.cancellation.domain.StageRecordEntity;
import ug.go.nira.cancellation.dto.Dtos.ActionInput;
import ug.go.nira.cancellation.dto.Dtos.ActionOption;
import ug.go.nira.cancellation.integration.UserDirectory;
import ug.go.nira.cancellation.repository.CaseRepository;
import ug.go.nira.cancellation.repository.StageRecordRepository;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.service.*;
import ug.go.nira.cancellation.workflow.WorkflowDef;
import ug.go.nira.cancellation.workflow.WorkflowDef.*;
import ug.go.nira.cancellation.workflow.WorkflowValidator;

/**
 * The single place where a case changes state. Everything is driven by the pinned workflow definition:
 * no status, stage or role name is hard-coded here.
 */
@Service
@RequiredArgsConstructor
class ActionServiceImpl implements ActionService {
    private static final String OPEN = "OPEN", CLOSED = "CLOSED";

    /** How long an interview flag stays valid. Set in application.yml (cancellation.timers.interview-validity-days); overrides the workflow's stage timer. */
    @org.springframework.beans.factory.annotation.Value("${cancellation.timers.interview-validity-days:30}")
    private int interviewValidityDays;
    private final CaseRepository cases;
    private final StageRecordRepository stages;
    private final WorkflowService workflows;
    private final AssignmentService assignments;
    private final ReferenceDataService refs;
    private final DocumentService documents;
    private final CaseHistoryService history;
    private final OutboxService outbox;
    private final UserDirectory users;
    private final Clock clock;

    // ------------------------------------------------------------------ public API

    @Override
    @Transactional
    public CaseEntity execute(UUID caseId, String actionCode, Long expectedVersion, Actor actor, ActionInput input) {
        CaseEntity c = cases.lockById(caseId).orElseThrow(() -> ApiException.notFound("Case"));
        if (expectedVersion != null && !expectedVersion.equals(c.getVersion()))
            throw ApiException.conflict("STALE_VERSION", "The case was changed by someone else; reload and retry");
        return apply(c, actionCode, actor, input == null ? ActionInput.EMPTY : input);
    }

    @Override
    @Transactional
    public CaseEntity executeSystem(UUID caseId, String actionCode) {
        return execute(caseId, actionCode, null, Actor.SYSTEM, ActionInput.EMPTY);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ActionOption> availableActions(CaseEntity c, Actor actor) {
        WorkflowDef wf = workflows.get(c.getWorkflowVersion()).def();
        List<ActionOption> out = new ArrayList<>();
        if (c.getClosedAt() != null) return out;
        for (ActionDef a : wf.actions()) {
            if (a.system() || !fromMatches(a, c.getStatus())) continue;
            if (a.roles().stream().noneMatch(actor.roles()::contains)) continue;
            boolean assigned = !a.requiresAssignment() || actor.has("SYSTEM_ADMIN") || Objects.equals(c.getAssignedToId(), actor.id());
            String reason = assigned ? null : "The case is not assigned to you";
            if (reason == null) { List<String> g = guardFailures(a, c); if (!g.isEmpty()) reason = g.get(0); }
            if (reason == null && a.extendTimer() != null) {
                var open = stages.findFirstByCaseIdAndStateAndStageCode(c.getId(), OPEN, a.extendTimer());
                if (open.isPresent() && open.get().getExtendedCount() >= wf.stage(a.extendTimer()).timer().extend().maxTimes()) reason = "The timer was already extended";
            }
            List<String> docs = a.documentStage() == null ? List.of() : refs.mandatoryDocuments(a.documentStage(), c.getIdType());
            out.add(new ActionOption(a.code(), a.label(), reason == null, reason, a.fieldsOrEmpty(), a.commentRequired(), docs, a.documentWhen()));
        }
        return out;
    }

    // ------------------------------------------------------------------ the engine

    private CaseEntity apply(CaseEntity c, String actionCode, Actor actor, ActionInput req) {
        WorkflowDef wf = workflows.get(c.getWorkflowVersion()).def();
        ActionDef a = wf.action(actionCode);
        if (a == null) throw ApiException.invalid("UNKNOWN_ACTION", "Unknown action " + actionCode);
        boolean isSystem = actor == Actor.SYSTEM;
        if (a.system() != isSystem) throw ApiException.forbidden(a.system() ? "System action" : "Not a system action");
        if (c.getClosedAt() != null) throw ApiException.conflict("CASE_CLOSED", "The case is closed");
        if (!fromMatches(a, c.getStatus()))
            throw ApiException.conflict("NOT_ALLOWED_IN_STATUS", "Action " + actionCode + " is not available in status " + c.getStatus());
        if (!isSystem) {
            if (a.roles().stream().noneMatch(actor.roles()::contains)) throw ApiException.forbidden("Your role cannot perform " + actionCode);
            if (a.requiresAssignment() && !actor.has("SYSTEM_ADMIN") && !Objects.equals(c.getAssignedToId(), actor.id()))
                throw ApiException.forbidden("The case is not assigned to you");
        }

        Map<String, Object> input = new LinkedHashMap<>(req.dataOrEmpty());
        Object embedded = input.remove("comment");
        String comment = req.comment() != null ? req.comment() : (embedded == null ? null : embedded.toString());
        Map<String, Object> data = validateFields(a, input, comment);
        if (a.commentRequired() && (comment == null || comment.isBlank()))
            throw ApiException.invalid("COMMENT_REQUIRED", "A comment is required for this action");
        List<String> failed = guardFailures(a, c);
        if (!failed.isEmpty()) throw ApiException.invalid("GUARD_FAILED", failed.get(0));
        checkDocuments(a, c, data, req.docsOrEmpty());

        Map<String, Object> attrs = Json.readMap(c.getAttrs());
        OffsetDateTime now = OffsetDateTime.now(clock);
        String to = WorkflowValidator.SAME.equals(a.to()) ? c.getStatus() : a.to();
        Status toStatus = wf.status(to);

        // ---- assignment
        AssignmentService.Assigned next;
        if ("REASSIGN".equals(a.builtin())) {
            String uid = String.valueOf(data.get("assigneeId"));
            next = reassignTarget(wf, c, uid);
        } else {
            next = assignments.resolve(wf, a.assignee(), c, c.getReporterId(), data);
        }
        // Whoever a case is handed to as Legal Officer becomes its owner (so an administrator's reassignment, or a fallback to the
        // next officer when the former one is no longer active, moves the owner too). The owner is where cases return to.
        if (next != null && next.id() != null && AssignmentService.OWNER_ROLE.equals(next.role())) {
            c.setOwnerId(next.id()); c.setOwnerName(next.name()); c.setOwnerRole(next.role());
        }
        // Remember who sent the case to the district: the case comes back to that person (BRD 7.3.4).
        if (AssignmentService.DISTRICT_REVIEW.equals(to) && !AssignmentService.DISTRICT_REVIEW.equals(c.getStatus()) && c.getAssignedToId() != null) {
            Map<String, Object> ref = new LinkedHashMap<>();
            ref.put("id", c.getAssignedToId()); ref.put("name", c.getAssignedToName()); ref.put("role", c.getAssignedToRole());
            attrs.put(AssignmentService.REFERRER_ATTR, ref);
        }
        AssignmentService.Assigned holder = next != null ? next
                : new AssignmentService.Assigned(c.getAssignedToId(), c.getAssignedToName(), c.getAssignedToRole());

        // ---- stage records
        String unitCode = null;
        for (Field f : a.fieldsOrEmpty()) if ("unit".equals(f.bind()) && data.get(f.name()) != null) unitCode = data.get(f.name()).toString();
        // "attr" fields are also kept on the case, so lists can show them without reading stage records (the reversal reason)
        for (Field f : a.fieldsOrEmpty()) if ("attr".equals(f.bind()) && data.get(f.name()) != null) attrs.put(f.name(), data.get(f.name()));
        Map<String, Object> stageData = new LinkedHashMap<>(data);

        if (!a.closesOrEmpty().isEmpty()) {
            for (StageRecordEntity s : stages.findByCaseIdAndStateAndStageCodeIn(c.getId(), OPEN, a.closesOrEmpty()))
                close(s, now, actor.id(), a.code(), comment);
        }
        if (a.writesStage() != null) {
            StageRecordEntity s = stages.findFirstByCaseIdAndStateAndStageCode(c.getId(), OPEN, a.writesStage())
                    .orElseThrow(() -> ApiException.conflict("NO_OPEN_STAGE", "There is no open " + a.writesStage() + " stage to update"));
            Map<String, Object> merged = Json.readMap(s.getData());
            merged.putAll(stageData);
            s.setData(Json.write(merged));
        }
        if (a.opens() != null) {
            Stage st = wf.stage(a.opens());
            OffsetDateTime due = st.timer() == null ? null : now.plusDays("INTERVIEW".equals(st.code()) ? Math.max(1, interviewValidityDays) : st.timer().days());
            addStage(c.getId(), a.opens(), OPEN, holder, st.unitType(), unitCode, actor.id(), now, due, null, comment, stageData);
            if (st.unitType() != null && unitCode != null) attrs.put(st.unitType().toLowerCase(Locale.ROOT), unitCode);
        }
        if (a.records() != null) addStage(c.getId(), a.records(), CLOSED, holder, null, null, actor.id(), now, null, a.code(), comment, stageData);
        if (a.extendTimer() != null) {
            WorkflowDef.Timer.Extend ex = wf.stage(a.extendTimer()).timer().extend();
            StageRecordEntity s = stages.findFirstByCaseIdAndStateAndStageCode(c.getId(), OPEN, a.extendTimer())
                    .orElseThrow(() -> ApiException.conflict("NO_OPEN_STAGE", "There is no open " + a.extendTimer() + " stage"));
            if (s.getExtendedCount() >= ex.maxTimes()) throw ApiException.invalid("EXTENSION_EXHAUSTED", "The timer was already extended the maximum number of times");
            s.setDueAt(s.getDueAt().plusDays(ex.days()));
            s.setExtendedCount(s.getExtendedCount() + 1);
        }
        boolean closing = toStatus != null && toStatus.terminal();
        if (closing) for (StageRecordEntity s : stages.findByCaseIdAndState(c.getId(), OPEN)) close(s, now, actor.id(), a.code(), null);

        // ---- case row
        int eventSeq = history.nextSequence(c.getId());
        documents.attach(c.getId(), req.docsOrEmpty(), eventSeq);
        String from = c.getStatus();
        if (next != null) { c.setAssignedToId(next.id()); c.setAssignedToName(next.name()); c.setAssignedToRole(next.role()); c.setAssignedAt(now); }
        c.setStatus(to);
        c.setStageDueAt(stages.earliestOpenDue(c.getId()).orElse(null));
        c.setAttrs(Json.write(attrs));
        c.setClosedAt(closing ? now : null);
        c.setUpdatedAt(now);
        c.setUpdatedBy(actor.id());
        cases.saveAndFlush(c);       // bumps the version; the row lock makes a concurrent writer impossible

        Map<String, Object> details = new LinkedHashMap<>(data);
        if (next != null) details.put("assignedTo", next.id());
        history.record(c.getId(), eventSeq, a.code(), from, to, actor, comment, details, now);

        for (String h : a.hooksOrEmpty())
            outbox.enqueue(c.getId(), "HOOK", Map.of("hook", h, "applicationId", c.getApplicationId(), "status", to), c.getId() + ":" + eventSeq + ":HOOK:" + h);
        // A cleared case ends the stop-list in the ID system (BRD 6.2 rule 7). Working decision, not client-confirmed: done here for the
        // CLEARED status so it also applies to workflow versions that do not list the hook.
        if ("CLEARED".equals(to) && !"CLEARED".equals(from) && !a.hooksOrEmpty().contains("CLEAR_STOPLIST"))
            outbox.enqueue(c.getId(), "HOOK", Map.of("hook", "CLEAR_STOPLIST", "applicationId", c.getApplicationId(), "status", to), c.getId() + ":" + eventSeq + ":HOOK:CLEAR_STOPLIST");
        if (a.notifyEvent() != null)
            outbox.enqueue(c.getId(), "NOTIFY", Map.of("event", a.notifyEvent(), "applicationId", c.getApplicationId()), c.getId() + ":" + eventSeq + ":NOTIFY:" + a.notifyEvent());
        return c;
    }

    // ------------------------------------------------------------------ helpers

    private static boolean fromMatches(ActionDef a, String status) { return a.from().contains("*") || a.from().contains(status); }

    private void close(StageRecordEntity s, OffsetDateTime now, String by, String outcome, String comment) {
        s.setState(CLOSED);
        s.setClosedAt(now);
        s.setClosedBy(by);
        s.setOutcome(outcome);
        if (comment != null) s.setComments(comment);
    }

    /**
     * An administrator may hand a case only to an active user of the role the case is waiting on, and for a unit-scoped stage
     * (a district review) only to one of that unit: the same pool round-robin would pick from.
     */
    private AssignmentService.Assigned reassignTarget(WorkflowDef wf, CaseEntity c, String uid) {
        WorkflowDef.Role role = c.getAssignedToRole() == null ? null : wf.roles().get(c.getAssignedToRole());
        if (role == null) throw ApiException.invalid("NO_ROLE", "The case is not waiting on a role, so it cannot be reassigned");
        String unit = stages.findByCaseIdAndState(c.getId(), OPEN).stream().map(StageRecordEntity::getUnitCode)
                .filter(Objects::nonNull).findFirst().orElse(null);
        var u = users.usersInRole(role.keycloakRole(), unit).stream().filter(x -> x.id().equals(uid)).findFirst()
                .orElseThrow(() -> ApiException.invalid("INVALID_ASSIGNEE",
                        "The user is not an active " + role.label() + (unit == null ? "" : " of " + unit)));
        return new AssignmentService.Assigned(u.id(), u.name(), c.getAssignedToRole());
    }

    private void addStage(UUID caseId, String code, String state, AssignmentService.Assigned who, String unitType, String unitCode, String by,
                          OffsetDateTime now, OffsetDateTime due, String outcome, String comment, Map<String, Object> data) {
        StageRecordEntity s = new StageRecordEntity();
        s.setCaseId(caseId);
        s.setSeq(stages.nextSeq(caseId));
        s.setStageCode(code);
        s.setState(state);
        s.setAssignedToId(who.id()); s.setAssignedToName(who.name()); s.setAssignedToRole(who.role());
        s.setUnitType(unitType); s.setUnitCode(unitCode);
        s.setOpenedAt(now); s.setOpenedBy(by); s.setDueAt(due);
        s.setOutcome(outcome); s.setComments(comment);
        if (CLOSED.equals(state)) { s.setClosedAt(now); s.setClosedBy(by); }
        s.setData(Json.write(data));
        stages.saveAndFlush(s);      // flushed so the next sequence number is computed from it
    }

    private List<String> guardFailures(ActionDef a, CaseEntity c) {
        List<String> out = new ArrayList<>();
        for (Guard g : a.guardsOrEmpty()) {
            if (g.whenStatusIn() != null && !g.whenStatusIn().contains(c.getStatus())) continue;
            boolean ok;
            if ("caseField".equals(g.type())) {
                Object v = switch (g.field()) {
                    case "idType" -> c.getIdType();
                    case "reasonCode" -> c.getReasonCode();
                    case "requestingEntity" -> c.getRequestingEntity();
                    default -> null;
                };
                ok = Objects.equals(v, g.value());
            } else {
                Map<String, Object> d = stages.findFirstByCaseIdAndStageCodeOrderBySeqDesc(c.getId(), g.stage()).map(s -> Json.readMap(s.getData())).orElseGet(LinkedHashMap::new);
                if (g.fields() != null) ok = g.fields().stream().allMatch(f -> d.get(f) != null && !d.get(f).toString().isBlank());
                else ok = Objects.equals(d.get(g.field()), g.value());
            }
            if (!ok) out.add(g.message() == null ? "Condition not met" : g.message());
        }
        return out;
    }

    private Map<String, Object> validateFields(ActionDef a, Map<String, Object> input, String comment) {
        List<String> errs = new ArrayList<>();
        Set<String> known = new HashSet<>();
        Map<String, Object> out = new LinkedHashMap<>();
        for (Field f : a.fieldsOrEmpty()) {
            known.add(f.name());
            if ("comment".equals(f.name())) { if (f.required() && (comment == null || comment.isBlank())) errs.add("comment: required"); continue; }
            Object v = input.get(f.name());
            boolean blank = v == null || (v instanceof String s && s.isBlank());
            boolean required = f.required();
            if (!required && f.requiredWhen() != null) {
                Object other = input.get((String) f.requiredWhen().get("field"));
                required = Objects.equals(other, f.requiredWhen().get("equals"));
            }
            if (blank) { if (required) errs.add(f.name() + ": required"); continue; }
            switch (f.type()) {
                case "boolean" -> { if (!(v instanceof Boolean)) errs.add(f.name() + ": must be true or false"); }
                case "date" -> {
                    try {
                        LocalDate d = LocalDate.parse(v.toString()), today = LocalDate.now(clock);
                        if ("NOT_FUTURE".equals(f.dateLimit()) && d.isAfter(today)) errs.add(f.name() + ": cannot be in the future");
                        if ("NOT_PAST".equals(f.dateLimit()) && d.isBefore(today)) errs.add(f.name() + ": cannot be in the past");
                    } catch (DateTimeParseException e) { errs.add(f.name() + ": must be a date (yyyy-MM-dd)"); }
                }
                case "number" -> { if (!(v instanceof Number)) errs.add(f.name() + ": must be a number"); }
                case "ref" -> { if (!refs.isActive(f.refType(), v.toString())) errs.add(f.name() + ": '" + v + "' is not a valid " + f.refType()); }
                default -> {
                    if (!(v instanceof String s)) errs.add(f.name() + ": must be text");
                    else if (f.maxLength() != null && s.length() > f.maxLength()) errs.add(f.name() + ": longer than " + f.maxLength());
                    else if (s.length() > 4000) errs.add(f.name() + ": too long");
                }
            }
            out.put(f.name(), v);
        }
        for (String k : input.keySet()) if (!known.contains(k)) errs.add(k + ": not a field of this action");
        if (!errs.isEmpty()) throw ApiException.invalid("VALIDATION", "Please correct the highlighted fields", errs);
        return out;
    }

    private void checkDocuments(ActionDef a, CaseEntity c, Map<String, Object> data, List<UUID> docIds) {
        Set<String> required = new LinkedHashSet<>();
        if (a.documentStage() != null) required.addAll(refs.mandatoryDocuments(a.documentStage(), c.getIdType()));
        DocumentWhen dw = a.documentWhen();
        if (dw != null && Objects.equals(data.get(dw.field()), dw.value()))
            for (String cat : dw.categories()) required.add(dw.stage() + "|" + cat);
        if (required.isEmpty()) return;
        Set<String> have = documents.stagedTypes(docIds);
        List<String> missing = required.stream().filter(r -> !have.contains(r)).toList();
        if (!missing.isEmpty()) throw ApiException.invalid("DOCUMENTS_REQUIRED", "Mandatory documents are missing", missing);
    }
}
