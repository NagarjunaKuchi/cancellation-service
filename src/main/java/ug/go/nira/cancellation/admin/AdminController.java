package ug.go.nira.cancellation.admin;

import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import ug.go.nira.cancellation.cases.ActionEngine;
import ug.go.nira.cancellation.cases.RefData;
import ug.go.nira.cancellation.common.ApiException;
import ug.go.nira.cancellation.security.*;
import ug.go.nira.cancellation.workflow.*;

/** Workflow configuration and reference data. Workflow changes: validate -> save draft -> publish (versioned; running cases keep their version). */
@RestController
@RequestMapping("/api/v1")
public class AdminController {
    public record VersionInfo(int version, String state, String comment, String createdBy, java.time.OffsetDateTime createdAt, java.time.OffsetDateTime activatedAt) {}
    public record RefBody(String label, Boolean active, Integer sortOrder, Map<String, Object> meta) {}

    private final JdbcClient jdbc; private final WorkflowRegistry registry; private final RefData refs; private final ActorResolver actors;
    public AdminController(JdbcClient jdbc, WorkflowRegistry registry, RefData refs, ActorResolver actors) { this.jdbc = jdbc; this.registry = registry; this.refs = refs; this.actors = actors; }

    private Actor admin() { Actor a = actors.current(); if (!a.has("SYSTEM_ADMIN")) throw ApiException.forbidden("Administrator role required"); return a; }

    @GetMapping("/workflow")
    WorkflowDef activeWorkflow() { actors.current(); return registry.active().def(); }

    @GetMapping("/admin/workflow/versions")
    List<VersionInfo> versions() {
        admin();
        return jdbc.sql("SELECT version, state, comment, created_by, created_at, activated_at FROM cs_workflow_config ORDER BY version DESC")
                .query((rs, i) -> new VersionInfo(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getObject(5, java.time.OffsetDateTime.class), rs.getObject(6, java.time.OffsetDateTime.class))).list();
    }

    @PostMapping("/admin/workflow/validate")
    WorkflowValidator.Result validate(@RequestBody WorkflowDef def) { admin(); return WorkflowValidator.validate(def, refs.types(), refs.notificationEvents()); }

    @PostMapping("/admin/workflow/drafts")
    @Transactional
    Map<String, Object> saveDraft(@RequestBody WorkflowDef def, @RequestParam(required = false) String comment) {
        Actor a = admin();
        var r = WorkflowValidator.validate(def, refs.types(), refs.notificationEvents());
        if (!r.ok()) throw ApiException.invalid("INVALID_WORKFLOW", "The workflow definition has errors", r.errors());
        int v = jdbc.sql("SELECT coalesce(max(version),0)+1 FROM cs_workflow_config").query(Integer.class).single();
        jdbc.sql("INSERT INTO cs_workflow_config(version, definition, state, comment, created_by) VALUES (:v, CAST(:d AS jsonb), 'DRAFT', :c, :by)")
                .param("v", v).param("d", ActionEngine.json(def)).param("c", comment).param("by", a.id()).update();
        return Map.of("version", v, "warnings", r.warnings());
    }

    @PostMapping("/admin/workflow/{version}/publish")
    @Transactional
    Map<String, Object> publish(@PathVariable int version) {
        admin();
        String state = jdbc.sql("SELECT state FROM cs_workflow_config WHERE version=:v FOR UPDATE").param("v", version).query(String.class).optional().orElseThrow(() -> ApiException.notFound("Version"));
        if (!state.equals("DRAFT")) throw ApiException.conflict("NOT_A_DRAFT", "Only a draft can be published; to roll back, publish a new draft copied from an older version");
        var def = WorkflowRegistry.parse(jdbc.sql("SELECT definition::text FROM cs_workflow_config WHERE version=:v").param("v", version).query(String.class).single());
        var r = WorkflowValidator.validate(def, refs.types(), refs.notificationEvents());
        if (!r.ok()) throw ApiException.invalid("INVALID_WORKFLOW", "The workflow definition has errors", r.errors());
        jdbc.sql("UPDATE cs_workflow_config SET state='RETIRED' WHERE state='ACTIVE'").update();
        jdbc.sql("UPDATE cs_workflow_config SET state='ACTIVE', activated_at=now() WHERE version=:v").param("v", version).update();
        registry.refreshActive();
        return Map.of("active", version, "warnings", r.warnings());
    }

    /** Copies an older version into a new draft (rollback path). */
    @PostMapping("/admin/workflow/{version}/copy-to-draft")
    Map<String, Object> copy(@PathVariable int version) {
        Actor a = admin();
        String json = jdbc.sql("SELECT definition::text FROM cs_workflow_config WHERE version=:v").param("v", version).query(String.class).optional().orElseThrow(() -> ApiException.notFound("Version"));
        int v = jdbc.sql("SELECT coalesce(max(version),0)+1 FROM cs_workflow_config").query(Integer.class).single();
        jdbc.sql("INSERT INTO cs_workflow_config(version, definition, state, comment, created_by) VALUES (:v, CAST(:d AS jsonb), 'DRAFT', :c, :by)")
                .param("v", v).param("d", json).param("c", "Copy of v" + version).param("by", a.id()).update();
        return Map.of("version", v);
    }

    // ---- reference data

    public record RefItem(String code, String label, boolean active, int sortOrder, Map<String, Object> meta) {}

    @GetMapping("/ref-data/{type}")
    List<RefItem> ref(@PathVariable String type) {
        actors.current();
        return jdbc.sql("SELECT code, label, active, sort_order, meta::text FROM cs_ref_data WHERE type=:t AND active ORDER BY sort_order, label").param("t", type)
                .query((rs, i) -> new RefItem(rs.getString(1), rs.getString(2), rs.getBoolean(3), rs.getInt(4), readMeta(rs.getString(5)))).list();
    }

    @PutMapping("/admin/ref-data/{type}/{code}")
    Map<String, Object> upsert(@PathVariable String type, @PathVariable String code, @RequestBody RefBody b) {
        Actor a = admin();
        if (b.label() == null || b.label().isBlank()) throw ApiException.invalid("VALIDATION", "label is required");
        if (!type.matches("[A-Z_]{2,40}") || !code.matches("[A-Za-z0-9_|\\-]{1,100}")) throw ApiException.invalid("VALIDATION", "Invalid type or code");
        jdbc.sql("""
                INSERT INTO cs_ref_data(type, code, label, active, sort_order, meta, updated_at, updated_by)
                VALUES (:t,:c,:l,:a,:s,CAST(:m AS jsonb), now(), :by)
                ON CONFLICT (type, code) DO UPDATE SET label=:l, active=:a, sort_order=:s, meta=CAST(:m AS jsonb), updated_at=now(), updated_by=:by
                """).param("t", type).param("c", code).param("l", b.label()).param("a", b.active() == null || b.active()).param("s", b.sortOrder() == null ? 0 : b.sortOrder())
                .param("m", ActionEngine.json(b.meta() == null ? Map.of() : b.meta())).param("by", a.id()).update();
        return Map.of("type", type, "code", code);
    }

    private static Map<String, Object> readMeta(String s) { return s == null ? Map.of() : ug.go.nira.cancellation.cases.MetaReader.read(s); }
}
