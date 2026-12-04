package ug.go.nira.cancellation.cases;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.Clock;
import java.time.format.DateTimeParseException;
import java.util.*;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import ug.go.nira.cancellation.common.ApiException;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.workflow.*;
import ug.go.nira.cancellation.workflow.WorkflowDef.*;

/**
 * The single place where a case changes state. Everything is driven by the pinned workflow definition:
 * no status, stage or role name is hard-coded here.
 */
@Service
public class ActionEngine {
    public record ActionRequest(String comment, Map<String, Object> data, List<UUID> documentIds) {
        public Map<String, Object> dataOrEmpty() { return data == null ? Map.of() : data; }
        public List<UUID> docsOrEmpty() { return documentIds == null ? List.of() : documentIds; }
    }
    public record Availability(String code, String label, boolean enabled, String reason, List<Field> fields, boolean commentRequired,
                               List<String> requiredDocuments) {}

    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

    private final JdbcClient jdbc;
    private final WorkflowRegistry registry;
    private final Assigner assigner;
    private final RefData refs;
    private final Clock clock;

    public ActionEngine(JdbcClient jdbc, WorkflowRegistry registry, Assigner assigner, RefData refs, Clock clock) {
        this.jdbc = jdbc; this.registry = registry; this.assigner = assigner; this.refs = refs; this.clock = clock;
    }

    // ------------------------------------------------------------------ public API

    @Transactional
    public CaseRow execute(UUID caseId, String actionCode, Long expectedVersion, Actor actor, ActionRequest req) {
        CaseRow row = lock(caseId);
        if (expectedVersion != null && expectedVersion != row.version())
            throw ApiException.conflict("STALE_VERSION", "The case was changed by someone else; reload and retry");
        return apply(row, actionCode, actor, req);
    }

    /** Applies an action to an already locked case row. */
    CaseRow apply(CaseRow row, String actionCode, Actor actor, ActionRequest req) {
        WorkflowDef wf = registry.get(row.workflowVersion()).def();
        ActionDef a = wf.action(actionCode);
        if (a == null) throw ApiException.invalid("UNKNOWN_ACTION", "Unknown action " + actionCode);
        boolean isSystem = actor == Actor.SYSTEM;
        if (a.system() != isSystem) throw ApiException.forbidden(a.system() ? "System action" : "Not a system action");
        if (row.closedAt() != null) throw ApiException.conflict("CASE_CLOSED", "The case is closed");
        if (!a.from().contains("*") && !a.from().contains(row.status()))
            throw ApiException.conflict("NOT_ALLOWED_IN_STATUS", "Action " + actionCode + " is not available in status " + row.status());
        Set<String> actorRoles = actor.roles();
        if (!isSystem) {
            if (a.roles().stream().noneMatch(actorRoles::contains)) throw ApiException.forbidden("Your role cannot perform " + actionCode);
            if (a.requiresAssignment() && !actor.has("SYSTEM_ADMIN") && !Objects.equals(row.assignedToId(), actor.id()))
                throw ApiException.forbidden("The case is not assigned to you");
        }

        Map<String, Object> input = new LinkedHashMap<>(req.dataOrEmpty());
        String comment = req.comment() != null ? req.comment() : (String) input.remove("comment");
        input.remove("comment");
        Map<String, Object> data = validateFields(a, input, comment);
        if (a.commentRequired() && (comment == null || comment.isBlank()))
            throw ApiException.invalid("COMMENT_REQUIRED", "A comment is required for this action");
        for (String m : guardFailures(wf, a, row)) throw ApiException.invalid("GUARD_FAILED", m);
        checkDocuments(a, row, data, req.docsOrEmpty());

        Map<String, Object> attrs = readMap(row.attrs());
        OffsetDateTime now = OffsetDateTime.now(clock);
        String to = SAME.equals(a.to()) ? row.status() : a.to();
        Status toStatus = wf.status(to);

        // ---- assignment
        Assigner.Assigned next = null;
        if ("REASSIGN".equals(a.builtin())) {
            String uid = String.valueOf(data.get("assigneeId"));
            var u = assignerDirectory(uid);
            next = new Assigner.Assigned(u.id(), u.name(), row.assignedToRole());
        } else {
            next = assigner.resolve(wf, a.assignee(), row.reporterId(), attrs, data);
        }
        if (next != null && "LEGAL_OFFICER".equals(next.role()) && !"LEGAL_OWNER".equals(a.assignee() == null ? null : a.assignee().strategy()) && !attrs.containsKey("ownerId")) {
            attrs.put("ownerId", next.id()); attrs.put("ownerName", next.name()); attrs.put("ownerRole", next.role());
        }

        // ---- stage records
        String unitCode = null;
        for (Field f : a.fieldsOrEmpty()) if ("unit".equals(f.bind()) && data.get(f.name()) != null) unitCode = data.get(f.name()).toString();
        Map<String, Object> stageData = new LinkedHashMap<>(data);

        if (!a.closesOrEmpty().isEmpty())
            jdbc.sql("UPDATE cs_stage_record SET state='CLOSED', closed_at=:now, closed_by=:by, outcome=:o, comments=coalesce(:c, comments) WHERE case_id=:id AND state='OPEN' AND stage_code IN (:codes)")
                    .param("now", now).param("by", actor.id()).param("o", a.code()).param("c", comment).param("id", row.id()).param("codes", a.closesOrEmpty()).update();
        if (a.writesStage() != null) {
            int n = jdbc.sql("UPDATE cs_stage_record SET data = data || CAST(:d AS jsonb) WHERE case_id=:id AND state='OPEN' AND stage_code=:s")
                    .param("d", json(stageData)).param("id", row.id()).param("s", a.writesStage()).update();
            if (n == 0) throw ApiException.conflict("NO_OPEN_STAGE", "There is no open " + a.writesStage() + " stage to update");
        }
        if (a.opens() != null) {
            Stage st = wf.stage(a.opens());
            OffsetDateTime due = st.timer() == null ? null : now.plusDays(st.timer().days());
            Assigner.Assigned who = next != null ? next : new Assigner.Assigned(row.assignedToId(), row.assignedToName(), row.assignedToRole());
            insertStage(row.id(), a.opens(), "OPEN", who, st.unitType(), unitCode, actor.id(), now, due, null, comment, stageData);
            if (st.unitType() != null && unitCode != null) attrs.put(st.unitType().toLowerCase(Locale.ROOT), unitCode);
        }
        if (a.records() != null)
            insertStage(row.id(), a.records(), "CLOSED", next != null ? next : new Assigner.Assigned(row.assignedToId(), row.assignedToName(), row.assignedToRole()),
                    null, null, actor.id(), now, null, a.code(), comment, stageData);
        if (a.extendTimer() != null) {
            WorkflowDef.Timer.Extend ex = wf.stage(a.extendTimer()).timer().extend();
            Integer used = jdbc.sql("SELECT extended_count FROM cs_stage_record WHERE case_id=:id AND state='OPEN' AND stage_code=:s")
                    .param("id", row.id()).param("s", a.extendTimer()).query(Integer.class).optional().orElse(null);
            if (used == null) throw ApiException.conflict("NO_OPEN_STAGE", "There is no open " + a.extendTimer() + " stage");
            if (used >= ex.maxTimes()) throw ApiException.invalid("EXTENSION_EXHAUSTED", "The timer was already extended the maximum number of times");
            jdbc.sql("UPDATE cs_stage_record SET due_at = due_at + make_interval(days => :d), extended_count = extended_count + 1 WHERE case_id=:id AND state='OPEN' AND stage_code=:s")
                    .param("d", ex.days()).param("id", row.id()).param("s", a.extendTimer()).update();
        }
        if (toStatus != null && toStatus.terminal())
            jdbc.sql("UPDATE cs_stage_record SET state='CLOSED', closed_at=:now, closed_by=:by, outcome=:o WHERE case_id=:id AND state='OPEN'")
                    .param("now", now).param("by", actor.id()).param("o", a.code()).param("id", row.id()).update();

        // ---- case row
        int eventSeq = nextEventSeq(row.id());
        attachDocuments(row.id(), req.docsOrEmpty(), eventSeq);
        OffsetDateTime due = jdbc.sql("SELECT min(due_at) FROM cs_stage_record WHERE case_id=:id AND state='OPEN' AND due_at IS NOT NULL")
                .param("id", row.id()).query(OffsetDateTime.class).optional().orElse(null);
        boolean closing = toStatus != null && toStatus.terminal();
        int updated = jdbc.sql("""
                UPDATE cs_case SET status=:st, assigned_to_id=:aid, assigned_to_name=:an, assigned_to_role=:ar, assigned_at=:aat,
                       stage_due_at=:due, attrs=CAST(:attrs AS jsonb), closed_at=:closed, version=version+1, updated_at=:now, updated_by=:by
                 WHERE id=:id AND version=:v
                """)
                .param("st", to)
                .param("aid", next != null ? next.id() : row.assignedToId()).param("an", next != null ? next.name() : row.assignedToName())
                .param("ar", next != null ? next.role() : row.assignedToRole()).param("aat", next != null ? now : row.assignedAt())
                .param("due", due).param("attrs", json(attrs)).param("closed", closing ? now : null).param("now", now).param("by", actor.id())
                .param("id", row.id()).param("v", row.version()).update();
        if (updated != 1) throw ApiException.conflict("STALE_VERSION", "The case was changed concurrently");

        Map<String, Object> details = new LinkedHashMap<>(data);
        if (next != null) details.put("assignedTo", next.id());
        insertEvent(row.id(), eventSeq, a.code(), row.status(), to, actor, comment, details, now);

        for (String h : a.hooksOrEmpty()) enqueue(row.id(), "HOOK", Map.of("hook", h, "applicationId", row.applicationId(), "status", to), row.id() + ":" + eventSeq + ":HOOK:" + h);
        if (a.notifyEvent() != null) enqueue(row.id(), "NOTIFY", Map.of("event", a.notifyEvent(), "applicationId", row.applicationId()), row.id() + ":" + eventSeq + ":NOTIFY:" + a.notifyEvent());
        return lock(row.id());
    }

    // ------------------------------------------------------------------ introspection for the UI

    public List<Availability> availableActions(CaseRow row, Actor actor) {
        WorkflowDef wf = registry.get(row.workflowVersion()).def();
        List<Availability> out = new ArrayList<>();
        if (row.closedAt() != null) return out;
        for (ActionDef a : wf.actions()) {
            if (a.system() || !(a.from().contains("*") || a.from().contains(row.status()))) continue;
            if (a.roles().stream().noneMatch(actor.roles()::contains)) continue;
            boolean assigned = !a.requiresAssignment() || actor.has("SYSTEM_ADMIN") || Objects.equals(row.assignedToId(), actor.id());
            String reason = assigned ? null : "The case is not assigned to you";
            if (reason == null) { List<String> g = guardFailures(wf, a, row); if (!g.isEmpty()) reason = g.get(0); }
            if (reason == null && a.extendTimer() != null) {
                Integer used = jdbc.sql("SELECT extended_count FROM cs_stage_record WHERE case_id=:id AND state='OPEN' AND stage_code=:s")
                        .param("id", row.id()).param("s", a.extendTimer()).query(Integer.class).optional().orElse(null);
                if (used != null && used >= wf.stage(a.extendTimer()).timer().extend().maxTimes()) reason = "The timer was already extended";
            }
            List<String> docs = a.documentStage() == null ? List.of() : refs.mandatoryDocs(a.documentStage(), row.idType());
            out.add(new Availability(a.code(), a.label(), reason == null, reason, a.fieldsOrEmpty(), a.commentRequired(), docs));
        }
        return out;
    }

    // ------------------------------------------------------------------ internals

    static final String SAME = WorkflowValidator.SAME;

    CaseRow lock(UUID id) {
        return jdbc.sql("SELECT * FROM cs_case WHERE id=:id FOR UPDATE").param("id", id).query(CaseRow.class).optional()
                .orElseThrow(() -> ApiException.notFound("Case"));
    }

    private UserDirectoryUser assignerDirectory(String uid) {
        var u = assignerUsers.find(uid);
        return u.map(x -> new UserDirectoryUser(x.id(), x.name())).orElseThrow(() -> ApiException.invalid("UNKNOWN_USER", "No such user: " + uid));
    }
    private record UserDirectoryUser(String id, String name) {}
    @org.springframework.beans.factory.annotation.Autowired private ug.go.nira.cancellation.integration.UserDirectory assignerUsers;

    List<String> guardFailures(WorkflowDef wf, ActionDef a, CaseRow row) {
        List<String> out = new ArrayList<>();
        for (Guard g : a.guardsOrEmpty()) {
            if (g.whenStatusIn() != null && !g.whenStatusIn().contains(row.status())) continue;
            boolean ok;
            if ("caseField".equals(g.type())) {
                Object v = switch (g.field()) { case "idType" -> row.idType(); case "reasonCode" -> row.reasonCode(); case "requestingEntity" -> row.requestingEntity(); default -> null; };
                ok = Objects.equals(v, g.value());
            } else {
                Map<String, Object> d = latestStageData(row.id(), g.stage());
                if (g.fields() != null) ok = g.fields().stream().allMatch(f -> d.get(f) != null && !d.get(f).toString().isBlank());
                else ok = Objects.equals(d.get(g.field()), g.value());
            }
            if (!ok) out.add(g.message() == null ? "Condition not met" : g.message());
        }
        return out;
    }

    private Map<String, Object> latestStageData(UUID caseId, String stage) {
        String json = jdbc.sql("SELECT data::text FROM cs_stage_record WHERE case_id=:id AND stage_code=:s ORDER BY seq DESC LIMIT 1")
                .param("id", caseId).param("s", stage).query(String.class).optional().orElse("{}");
        return readMap(json);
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
                case "date" -> { try { LocalDate.parse(v.toString()); } catch (DateTimeParseException e) { errs.add(f.name() + ": must be a date (yyyy-MM-dd)"); } }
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

    private void checkDocuments(ActionDef a, CaseRow row, Map<String, Object> data, List<UUID> docIds) {
        Set<String> required = new LinkedHashSet<>();
        if (a.documentStage() != null) required.addAll(refs.mandatoryDocs(a.documentStage(), row.idType()));
        DocumentWhen dw = a.documentWhen();
        if (dw != null && Objects.equals(data.get(dw.field()), dw.value()))
            for (String c : dw.categories()) required.add(dw.stage() + "|" + c);
        if (required.isEmpty()) return;
        Set<String> have = docIds.isEmpty() ? Set.of() : new HashSet<>(jdbc.sql("SELECT doc_type FROM cs_document WHERE id IN (:ids) AND state='STAGED'")
                .param("ids", docIds).query(String.class).list());
        List<String> missing = required.stream().filter(r -> !have.contains(r)).toList();
        if (!missing.isEmpty()) throw ApiException.invalid("DOCUMENTS_REQUIRED", "Mandatory documents are missing", missing);
    }

    void attachDocuments(UUID caseId, List<UUID> ids, int seq) {
        if (ids.isEmpty()) return;
        int n = jdbc.sql("UPDATE cs_document SET state='ATTACHED', case_id=:c, stage_seq=:s WHERE id IN (:ids) AND state='STAGED'")
                .param("c", caseId).param("s", seq).param("ids", ids).update();
        if (n != ids.size()) throw ApiException.invalid("DOCUMENT_NOT_AVAILABLE", "One or more documents were not found or are already attached");
    }

    void insertStage(UUID caseId, String code, String state, Assigner.Assigned who, String unitType, String unitCode, String by,
                     OffsetDateTime now, OffsetDateTime due, String outcome, String comment, Map<String, Object> data) {
        int seq = jdbc.sql("SELECT coalesce(max(seq),0)+1 FROM cs_stage_record WHERE case_id=:id").param("id", caseId).query(Integer.class).single();
        jdbc.sql("""
                INSERT INTO cs_stage_record(case_id, seq, stage_code, state, assigned_to_id, assigned_to_name, assigned_to_role, unit_type, unit_code,
                                            opened_at, opened_by, due_at, outcome, comments, closed_at, closed_by, data)
                VALUES (:c,:s,:code,:st,:aid,:an,:ar,:ut,:uc,:now,:by,:due,:o,:cm,:cl,:clby,CAST(:d AS jsonb))
                """)
                .param("c", caseId).param("s", seq).param("code", code).param("st", state).param("aid", who.id()).param("an", who.name()).param("ar", who.role())
                .param("ut", unitType).param("uc", unitCode).param("now", now).param("by", by).param("due", due).param("o", outcome).param("cm", comment)
                .param("cl", "CLOSED".equals(state) ? now : null).param("clby", "CLOSED".equals(state) ? by : null).param("d", json(data)).update();
    }

    int nextEventSeq(UUID caseId) {
        return jdbc.sql("SELECT coalesce(max(event_seq),0)+1 FROM cs_case_event WHERE case_id=:id").param("id", caseId).query(Integer.class).single();
    }

    void insertEvent(UUID caseId, int seq, String action, String from, String to, Actor actor, String comment, Map<String, Object> details, OffsetDateTime at) {
        jdbc.sql("""
                INSERT INTO cs_case_event(case_id, event_seq, action, from_status, to_status, actor_id, actor_name, actor_role, comment, details, correlation_id, at)
                VALUES (:c,:s,:a,:f,:t,:aid,:an,:ar,:cm,CAST(:d AS jsonb),:corr,:at)
                """)
                .param("c", caseId).param("s", seq).param("a", action).param("f", from).param("t", to).param("aid", actor.id()).param("an", actor.name())
                .param("ar", actor.primaryRole()).param("cm", comment).param("d", json(details)).param("corr", MDC.get("correlationId")).param("at", at).update();
    }

    void enqueue(UUID caseId, String kind, Map<String, Object> payload, String dedupe) {
        jdbc.sql("INSERT INTO cs_outbox(case_id, kind, payload, dedupe_key) VALUES (:c,:k,CAST(:p AS jsonb),:d) ON CONFLICT (dedupe_key) DO NOTHING")
                .param("c", caseId).param("k", kind).param("p", json(payload)).param("d", dedupe).update();
    }

    public static String json(Object o) {
        try { return WorkflowJson.MAPPER.writeValueAsString(o); } catch (JacksonException e) { throw new IllegalStateException(e); }
    }
    public static Map<String, Object> readMap(String s) {
        try { return s == null || s.isBlank() ? new LinkedHashMap<>() : new LinkedHashMap<>(WorkflowJson.MAPPER.readValue(s, MAP)); }
        catch (JacksonException e) { throw new IllegalStateException(e); }
    }
}
