package ug.go.nira.cancellation.cases;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ug.go.nira.cancellation.common.ApiException;
import ug.go.nira.cancellation.integration.Gateways;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.workflow.*;
import ug.go.nira.cancellation.workflow.WorkflowDef.*;

@Service
public class CaseService {

    public record CreateCaseRequest(String idType, String idValue, LocalDate dateOfBirth, String reasonCode, String reasonComment,
                                    String requestingEntity, String requestingEntityOther, String contactEmail,
                                    String contactCountryCode, String contactPhone, List<UUID> documentIds, Boolean termsAccepted) {}

    public record CaseListItem(String applicationId, String idType, String idValueMasked, String status, String reasonCode,
                               String assignedToName, OffsetDateTime createdAt, OffsetDateTime stageDueAt) {}
    public record Page<T>(List<T> items, long total, int page, int size) {}
    public record QueueSummary(String code, String label, long count) {}
    public record StageView(int seq, String stageCode, String state, String assignedToName, String assignedToRole, String unitCode,
                            OffsetDateTime openedAt, OffsetDateTime dueAt, int extendedCount, String outcome, String comments,
                            OffsetDateTime closedAt, Map<String, Object> data) {}
    public record EventView(int eventSeq, String action, String fromStatus, String toStatus, String actorName, String actorRole,
                            String comment, Map<String, Object> details, OffsetDateTime at) {}
    public record DocView(UUID id, String docType, String fileName, long sizeBytes, int stageSeq, OffsetDateTime uploadedAt) {}
    public record CaseDetail(CaseRow header, String statusLabel, List<StageView> stages, List<EventView> events, List<DocView> documents,
                             List<ActionEngine.Availability> actions) {}

    private final JdbcClient jdbc;
    private final WorkflowRegistry registry;
    private final ActionEngine engine;
    private final Assigner assigner;
    private final RefData refs;
    private final Gateways.IdentityLookup identity;
    private final Clock clock;

    public CaseService(JdbcClient jdbc, WorkflowRegistry registry, ActionEngine engine, Assigner assigner, RefData refs,
                       Gateways.IdentityLookup identity, Clock clock) {
        this.jdbc = jdbc; this.registry = registry; this.engine = engine; this.assigner = assigner; this.refs = refs; this.identity = identity; this.clock = clock;
    }

    // ------------------------------------------------------------------ create (intake)

    @Transactional
    public CaseRow create(CreateCaseRequest r, String idempotencyKey, Actor actor) {
        var reg = registry.active();
        WorkflowDef wf = reg.def();
        Intake in = wf.intake();
        if (!actor.hasAny(in.roles())) throw ApiException.forbidden("Your role cannot submit a stop-listing");

        if (idempotencyKey != null) {
            Optional<CaseRow> existing = jdbc.sql("SELECT * FROM cs_case WHERE idempotency_key=:k").param("k", idempotencyKey).query(CaseRow.class).optional();
            if (existing.isPresent()) {
                if (!existing.get().reporterId().equals(actor.id())) throw ApiException.conflict("IDEMPOTENCY_KEY_USED", "The idempotency key belongs to another request");
                return existing.get();
            }
        }
        List<String> errs = new ArrayList<>();
        String idType = r.idType() == null ? "" : r.idType().trim().toUpperCase(Locale.ROOT);
        String idValue = r.idValue() == null ? "" : r.idValue().trim().toUpperCase(Locale.ROOT);
        if (!idType.equals("NIN") && !idType.equals("AIN")) errs.add("idType: must be NIN or AIN");
        if (idValue.isEmpty() || idValue.length() > 50) errs.add("idValue: required, up to 50 characters");
        if (!refs.isActive("STOPLIST_REASON", String.valueOf(r.reasonCode()))) errs.add("reasonCode: not a valid reason");
        if (!refs.isActive("REQUESTING_ENTITY", String.valueOf(r.requestingEntity()))) errs.add("requestingEntity: not a valid entity");
        if ("OTHER".equals(r.requestingEntity()) && (r.requestingEntityOther() == null || r.requestingEntityOther().isBlank())) errs.add("requestingEntityOther: required when entity is Other");
        if ("OTHER".equals(r.reasonCode()) && (r.reasonComment() == null || r.reasonComment().isBlank())) errs.add("reasonComment: required when reason is Other");
        if (r.dateOfBirth() == null && refs.flag("DOB_MANDATORY", false)) errs.add("dateOfBirth: required");
        if (!Boolean.TRUE.equals(r.termsAccepted())) errs.add("termsAccepted: the terms and conditions must be accepted");
        if (!errs.isEmpty()) throw ApiException.invalid("VALIDATION", "Please correct the highlighted fields", errs);

        Gateways.IdentityInfo info = identity.lookup(idType, idValue);
        if (!info.exists()) throw ApiException.invalid("ID_NOT_FOUND", "No such " + idType + " in the national register");
        if (r.dateOfBirth() != null && info.dateOfBirth() != null && !r.dateOfBirth().equals(info.dateOfBirth()) && refs.flag("DOB_MISMATCH_BLOCKS", false))
            throw ApiException.invalid("DOB_MISMATCH", "The date of birth does not match the register");

        // mandatory submission documents
        List<UUID> docs = r.documentIds() == null ? List.of() : r.documentIds();
        if (in.documentStage() != null) {
            List<String> need = refs.mandatoryDocs(in.documentStage(), idType);
            Set<String> have = docs.isEmpty() ? Set.of() : new HashSet<>(jdbc.sql("SELECT doc_type FROM cs_document WHERE id IN (:ids) AND state='STAGED'").param("ids", docs).query(String.class).list());
            List<String> missing = need.stream().filter(n -> !have.contains(n)).toList();
            if (!missing.isEmpty()) throw ApiException.invalid("DOCUMENTS_REQUIRED", "Mandatory documents are missing", missing);
        }

        UUID id = UUID.randomUUID();
        String appId = jdbc.sql("SELECT cs_next_application_id()").query(String.class).single();
        Map<String, Object> attrs = new LinkedHashMap<>();
        attrs.put("tncVersion", refs.setting("TNC_VERSION", "unversioned"));
        Assigner.Assigned who = assigner.resolve(wf, in.assignee(), actor.id(), attrs, Map.of());
        if (who != null && "LEGAL_OFFICER".equals(who.role())) { attrs.put("ownerId", who.id()); attrs.put("ownerName", who.name()); attrs.put("ownerRole", who.role()); }
        OffsetDateTime now = OffsetDateTime.now(clock);

        jdbc.sql("""
                INSERT INTO cs_case(id, application_id, id_type, id_value, date_of_birth, status, workflow_version, reason_code, reason_comment,
                                    requesting_entity, requesting_entity_other, reporter_id, reporter_name, contact_email, contact_country_code,
                                    contact_phone, assigned_to_id, assigned_to_name, assigned_to_role, assigned_at, attrs, idempotency_key, created_at, created_by, updated_at)
                VALUES (:id,:app,:it,:iv,:dob,:st,:wv,:rc,:rcm,:re,:reo,:rid,:rn,:em,:cc,:ph,:aid,:an,:ar,:aat,CAST(:attrs AS jsonb),:idem,:now,:by,:now)
                """)
                .param("id", id).param("app", appId).param("it", idType).param("iv", idValue).param("dob", r.dateOfBirth()).param("st", in.initialStatus())
                .param("wv", reg.version()).param("rc", r.reasonCode()).param("rcm", r.reasonComment()).param("re", r.requestingEntity())
                .param("reo", r.requestingEntityOther()).param("rid", actor.id()).param("rn", actor.name()).param("em", r.contactEmail())
                .param("cc", r.contactCountryCode()).param("ph", r.contactPhone())
                .param("aid", who == null ? null : who.id()).param("an", who == null ? null : who.name()).param("ar", who == null ? null : who.role())
                .param("aat", who == null ? null : now).param("attrs", ActionEngine.json(attrs)).param("idem", idempotencyKey).param("now", now).param("by", actor.id()).update();

        engine.attachDocuments(id, docs, 1);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("reasonCode", r.reasonCode()); details.put("requestingEntity", r.requestingEntity());
        engine.insertEvent(id, 1, "SUBMIT", null, in.initialStatus(), actor, r.reasonComment(), details, now);
        if (in.hooks() != null) for (String h : in.hooks())
            engine.enqueue(id, "HOOK", Map.of("hook", h, "applicationId", appId, "status", in.initialStatus()), id + ":1:HOOK:" + h);
        if (in.notifyEvent() != null)
            engine.enqueue(id, "NOTIFY", Map.of("event", in.notifyEvent(), "applicationId", appId), id + ":1:NOTIFY:" + in.notifyEvent());

        if (in.autoAction() != null) return engine.apply(engine.lock(id), in.autoAction(), Actor.SYSTEM, new ActionEngine.ActionRequest(null, null, null));
        return engine.lock(id);
    }

    // ------------------------------------------------------------------ read

    public CaseRow byApplicationId(String appId) {
        return jdbc.sql("SELECT * FROM cs_case WHERE application_id=:a").param("a", appId).query(CaseRow.class).optional().orElseThrow(() -> ApiException.notFound("Case"));
    }

    public boolean canView(Actor actor, CaseRow row) {
        WorkflowDef wf = registry.get(row.workflowVersion()).def();
        for (String r : actor.roles()) { Role role = wf.roles().get(r); if (role != null && role.searchAll()) return true; }
        Map<String, Object> attrs = ActionEngine.readMap(row.attrs());
        return actor.id().equals(row.assignedToId()) || actor.id().equals(row.reporterId()) || actor.id().equals(attrs.get("ownerId"));
    }

    public CaseDetail detail(String appId, Actor actor) {
        CaseRow row = byApplicationId(appId);
        if (!canView(actor, row)) throw ApiException.notFound("Case");   // do not reveal existence
        WorkflowDef wf = registry.get(row.workflowVersion()).def();
        List<StageView> stages = jdbc.sql("SELECT seq, stage_code, state, assigned_to_name, assigned_to_role, unit_code, opened_at, due_at, extended_count, outcome, comments, closed_at, data::text AS data FROM cs_stage_record WHERE case_id=:id ORDER BY seq")
                .param("id", row.id()).query((rs, i) -> new StageView(rs.getInt("seq"), rs.getString("stage_code"), rs.getString("state"), rs.getString("assigned_to_name"),
                        rs.getString("assigned_to_role"), rs.getString("unit_code"), rs.getObject("opened_at", OffsetDateTime.class), rs.getObject("due_at", OffsetDateTime.class),
                        rs.getInt("extended_count"), rs.getString("outcome"), rs.getString("comments"), rs.getObject("closed_at", OffsetDateTime.class), ActionEngine.readMap(rs.getString("data")))).list();
        List<EventView> events = jdbc.sql("SELECT event_seq, action, from_status, to_status, actor_name, actor_role, comment, details::text AS details, at FROM cs_case_event WHERE case_id=:id ORDER BY event_seq")
                .param("id", row.id()).query((rs, i) -> new EventView(rs.getInt("event_seq"), rs.getString("action"), rs.getString("from_status"), rs.getString("to_status"),
                        rs.getString("actor_name"), rs.getString("actor_role"), rs.getString("comment"), ActionEngine.readMap(rs.getString("details")), rs.getObject("at", OffsetDateTime.class))).list();
        List<DocView> docs = jdbc.sql("SELECT id, doc_type, file_name, size_bytes, coalesce(stage_seq,0) AS stage_seq, uploaded_at FROM cs_document WHERE case_id=:id AND state='ATTACHED' ORDER BY uploaded_at")
                .param("id", row.id()).query((rs, i) -> new DocView(rs.getObject("id", UUID.class), rs.getString("doc_type"), rs.getString("file_name"), rs.getLong("size_bytes"),
                        rs.getInt("stage_seq"), rs.getObject("uploaded_at", OffsetDateTime.class))).list();
        Status st = wf.status(row.status());
        return new CaseDetail(row, st == null ? row.status() : st.label(), stages, events, docs, engine.availableActions(row, actor));
    }

    // ------------------------------------------------------------------ queues and search

    public List<QueueSummary> queues(Actor actor) {
        WorkflowDef wf = registry.active().def();
        List<QueueSummary> out = new ArrayList<>();
        for (QueueDef q : wf.queues()) {
            if (!actor.hasAny(q.roles())) continue;
            out.add(new QueueSummary(q.code(), q.label(), queueCount(q, actor)));
        }
        return out;
    }

    private String where(QueueDef q, Map<String, Object> params, Actor actor) {
        StringBuilder w = new StringBuilder("1=1");
        if (!q.statuses().isEmpty()) { w.append(" AND status IN (:statuses)"); params.put("statuses", q.statuses()); }
        switch (q.scope()) {
            case "ASSIGNED" -> { w.append(" AND assigned_to_id = :me"); params.put("me", actor.id()); }
            case "OWNED" -> { w.append(" AND attrs->>'ownerId' = :me"); params.put("me", actor.id()); }
            case "REPORTER" -> { w.append(" AND reporter_id = :me"); params.put("me", actor.id()); }
            default -> {}
        }
        return w.toString();
    }

    private long queueCount(QueueDef q, Actor actor) {
        Map<String, Object> p = new HashMap<>();
        String w = where(q, p, actor);
        return jdbc.sql("SELECT count(*) FROM cs_case WHERE " + w).params(p).query(Long.class).single();
    }

    public Page<CaseListItem> queueCases(String code, Actor actor, int page, int size) {
        QueueDef q = registry.active().def().queue(code);
        if (q == null || !actor.hasAny(q.roles())) throw ApiException.notFound("Queue");
        size = Math.min(Math.max(size, 1), 100); page = Math.max(page, 0);
        Map<String, Object> p = new HashMap<>();
        String w = where(q, p, actor);
        long total = jdbc.sql("SELECT count(*) FROM cs_case WHERE " + w).params(p).query(Long.class).single();
        p.put("lim", size); p.put("off", (long) page * size);
        List<CaseListItem> items = jdbc.sql("SELECT * FROM cs_case WHERE " + w + " ORDER BY created_at DESC LIMIT :lim OFFSET :off").params(p).query(CaseRow.class).list()
                .stream().map(this::item).toList();
        return new Page<>(items, total, page, size);
    }

    /** Exact search by application id or NIN/AIN. */
    public List<CaseListItem> search(String q, Actor actor) {
        if (q == null || q.isBlank()) return List.of();
        String key = q.trim().toUpperCase(Locale.ROOT);
        return jdbc.sql("SELECT * FROM cs_case WHERE application_id=:k OR id_value=:k ORDER BY created_at DESC LIMIT 50").param("k", key).query(CaseRow.class).list()
                .stream().filter(r -> canView(actor, r)).map(this::item).toList();
    }

    private CaseListItem item(CaseRow r) {
        String v = r.idValue();
        String masked = v.length() <= 4 ? "****" : "*".repeat(v.length() - 4) + v.substring(v.length() - 4);
        return new CaseListItem(r.applicationId(), r.idType(), masked, r.status(), r.reasonCode(), r.assignedToName(), r.createdAt(), r.stageDueAt());
    }
}
