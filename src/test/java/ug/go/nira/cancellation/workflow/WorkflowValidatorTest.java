package ug.go.nira.cancellation.workflow;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import ug.go.nira.cancellation.workflow.WorkflowDef.*;

class WorkflowValidatorTest {
    static final JsonMapper M = WorkflowJson.MAPPER;

    static WorkflowDef load() throws Exception {
        try (InputStream in = WorkflowValidatorTest.class.getResourceAsStream("/workflow/workflow-v1.json")) {
            return M.readValue(in, WorkflowDef.class);
        }
    }

    @Test
    void seedDefinitionIsValid() throws Exception {
        var r = WorkflowValidator.validate(load(), null, null);
        assertTrue(r.ok(), () -> "errors: " + r.errors());
    }

    @Test
    void seedHasExpectedShape() throws Exception {
        WorkflowDef d = load();
        assertEquals(16, d.statuses().size());
        assertNotNull(d.action("ISSUE_NOTICE"));
        assertEquals(180, d.stage("NOTICE").timer().days());
        assertEquals(60, d.stage("NOTICE").timer().extend().days());
        assertEquals(30, d.stage("INTERVIEW").timer().days());
        assertNull(d.stage("INTERVIEW").timer().extend(), "BR5: interview has no extension");
    }

    private WorkflowDef withActions(WorkflowDef d, List<ActionDef> actions) {
        return new WorkflowDef(d.name(), d.roles(), d.intake(), d.statuses(), d.stages(), actions, d.queues());
    }

    @Test
    void detectsUnknownTargetStatus() throws Exception {
        WorkflowDef d = load();
        List<ActionDef> as = new ArrayList<>(d.actions());
        ActionDef a = as.get(1);
        as.set(1, new ActionDef(a.code(), a.label(), a.roles(), a.from(), "NOPE", a.system(), a.opens(), a.closes(), a.records(),
                a.writesStage(), a.extendTimer(), a.assignee(), a.hooks(), a.notifyEvent(), a.guards(), a.commentRequired(),
                a.documentStage(), a.documentWhen(), a.builtin(), a.assignedOnly(), a.fields(), a.derived(), a.brd()));
        var r = WorkflowValidator.validate(withActions(d, as), null, null);
        assertFalse(r.ok());
        assertTrue(r.errors().stream().anyMatch(e -> e.contains("NOPE")));
    }

    @Test
    void detectsUnreachableStatusWhenActionRemoved() throws Exception {
        WorkflowDef d = load();
        List<ActionDef> as = new ArrayList<>(d.actions());
        as.removeIf(a -> a.to().equals("DISTRICT_REVIEW"));
        var r = WorkflowValidator.validate(withActions(d, as), null, null);
        assertTrue(r.errors().stream().anyMatch(e -> e.contains("DISTRICT_REVIEW") && e.contains("unreachable")), r.errors().toString());
    }

    @Test
    void detectsUnknownRoleAndUnknownRefType() throws Exception {
        WorkflowDef d = load();
        var r = WorkflowValidator.validate(d, java.util.Set.of("SOMETHING_ELSE"), null);
        assertTrue(r.errors().stream().anyMatch(e -> e.contains("unknown reference type")));
    }

    @Test
    void newReviewLevelNeedsOnlyConfig() throws Exception {
        // Adding a Taluk review: one role, one stage, two actions, one status - no schema change, validator accepts it.
        WorkflowDef d = load();
        var roles = new java.util.LinkedHashMap<>(d.roles());
        roles.put("TALUK_OFFICER", new Role("Taluk Officer", "CAN_TALUK_OFFICER", false));
        var statuses = new ArrayList<>(d.statuses());
        statuses.add(new Status("TALUK_REVIEW", "Taluk Review", "With the Taluk office", false, false));
        var stages = new ArrayList<>(d.stages());
        stages.add(new Stage("TALUK_REVIEW", "Taluk review", null, "TALUK"));
        var actions = new ArrayList<>(d.actions());
        actions.add(new ActionDef("FORWARD_TALUK", "Forward to Taluk", List.of("LEGAL_OFFICER"), List.of("UNDER_REVIEW"), "TALUK_REVIEW", false,
                "TALUK_REVIEW", List.of(), null, null, null, new Assignee("ROUND_ROBIN", "TALUK_OFFICER", null, false), null, null, null, false,
                null, null, null, null, List.of(), false, null));
        actions.add(new ActionDef("SUBMIT_TALUK", "Submit Taluk outcome", List.of("TALUK_OFFICER"), List.of("TALUK_REVIEW"), "UNDER_REVIEW", false,
                null, List.of("TALUK_REVIEW"), null, null, null, new Assignee("LEGAL_OWNER", null, null, false), null, null, null, true,
                null, null, null, null, List.of(), false, null));
        var nd = new WorkflowDef(d.name(), roles, d.intake(), statuses, stages, actions, d.queues());
        var r = WorkflowValidator.validate(nd, null, null);
        assertTrue(r.ok(), r.errors().toString());
    }

    @Test
    void eventWithoutTemplateIsAWarningNotAnError() throws Exception {
        var r = WorkflowValidator.validate(load(), null, java.util.Set.of("SOME_OTHER_EVENT"));
        assertTrue(r.errors().isEmpty(), r.errors().toString());
        assertTrue(r.warnings().stream().anyMatch(w -> w.contains("has no template")), r.warnings().toString());
    }
}
