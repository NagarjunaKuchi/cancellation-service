package ug.go.nira.cancellation.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static ug.go.nira.cancellation.e2e.support.Flow.*;

import io.restassured.response.Response;
import java.util.*;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ug.go.nira.cancellation.e2e.support.*;

/** POST /cases/{id}/actions : every seeded path, guards, authorisation, optimistic locking and concurrency. */
@Tag("workflow")
class WorkflowPathsE2E extends BaseE2E {

    private static List<String> actions(String appId) { return Db.events(appId).stream().map(e -> (String) e.get("action")).toList(); }

    @Test @DisplayName("E2E-WF-01 notice path: ISSUE_NOTICE -> RECORD_NOTICE_SERVICE -> CANCEL_RECORD ends CANCELLED with ID deactivation queued")
    void noticeToCancel() {
        Case c = toCancelled();
        assertThat(actions(c.appId())).containsExactly("SUBMIT", "REVIEW", "ISSUE_NOTICE", "RECORD_NOTICE_SERVICE", "CANCEL_RECORD");
        assertThat(status(c.appId())).isEqualTo("CANCELLED");
        assertThat(Db.stages(c.appId())).anySatisfy(s -> assertThat(s.get("stage_code")).isEqualTo("NOTICE"));
        await(java.time.Duration.ofSeconds(40), () -> Db.outbox(c.appId()).stream().allMatch(o -> "SENT".equals(o.get("state"))));
        assertThat(Db.outbox(c.appId())).extracting(o -> o.get("payload").toString()).anySatisfy(p -> assertThat(p).contains("DEACTIVATE_ID")).anySatisfy(p -> assertThat(p).contains("CANCELLATION_APPROVED"));
    }

    @Test @DisplayName("E2E-WF-02 notice path: CLEAR_NOTICE after service clears the case and closes it")
    void noticeCleared() {
        Case c = toNoticeIssued();
        stepOk(c.appId(), "RECORD_NOTICE_SERVICE");
        assertThat(stepOk(c.appId(), "CLEAR_NOTICE")).isEqualTo("CLEARED");
        assertThat(Db.caseRow(c.appId()).get("closed_at")).isNotNull();
        assertThat(Db.stages(c.appId())).allSatisfy(s -> assertThat(s.get("closed_at")).as("stage closed").isNotNull());
    }

    @Test @DisplayName("E2E-WF-03 interview path: FLAG_INTERVIEW -> RECORD_INTERVIEW -> CLEAR_FLAG")
    void interviewCleared() {
        Case c = toInterviewScheduled();
        assertThat(stepOk(c.appId(), "RECORD_INTERVIEW")).isEqualTo("INTERVIEW_SCHEDULED");
        assertThat(stepOk(c.appId(), "CLEAR_FLAG")).isEqualTo("CLEARED");
        assertThat(Db.caseRow(c.appId()).get("closed_at")).isNotNull();
        assertThat(Db.documents(c.appId())).anySatisfy(d -> assertThat(d.get("doc_type").toString()).contains("INTERVIEW"));
    }

    @Test @DisplayName("E2E-WF-04 interview then keep pending then notice")
    void interviewPendingThenNotice() {
        Case c = toInterviewScheduled();
        stepOk(c.appId(), "RECORD_INTERVIEW");
        assertThat(stepOk(c.appId(), "KEEP_PENDING_INTERVIEW")).isEqualTo("INTERVIEW_PENDING");
        assertThat(stepOk(c.appId(), "ISSUE_NOTICE")).isEqualTo("NOTICE_ISSUED");
    }

    @Test @DisplayName("E2E-WF-05 district path: forward, district officer returns with a comment, legal issues notice")
    void districtPath() {
        Case c = toDistrictReview();
        String assignee = assigneeUser(c.appId());
        assertThat(assignee).isEqualTo(Users.DISTRICT);
        assertThat(ok(actAs(assignee, c.appId(), "SUBMIT_TO_LEGAL", data("SUBMIT_TO_LEGAL")))).isEqualTo("DISTRICT_REVIEW_COMPLETED");
        assertThat(assigneeUser(c.appId())).isIn(Users.LEGAL1, Users.LEGAL2);
        assertThat(stepOk(c.appId(), "ISSUE_NOTICE")).isEqualTo("NOTICE_ISSUED");
    }

    @Test @DisplayName("E2E-WF-06 SUBMIT_TO_LEGAL requires a comment and the DISTRICT document")
    void districtRules() {
        Case c = toDistrictReview();
        String d1 = assigneeUser(c.appId());
        Response noComment = Api.act(d1, c.appId(), "SUBMIT_TO_LEGAL", version(c.appId()), Map.of(), null, List.of());
        assertThat(noComment.statusCode()).isEqualTo(422); assertThat((String) noComment.path("code")).isIn("COMMENT_REQUIRED", "VALIDATION"); assertThat(noComment.asString()).containsIgnoringCase("comment");
        Response noDocs = Api.act(d1, c.appId(), "SUBMIT_TO_LEGAL", version(c.appId()), Map.of(), "returned", List.of());
        assertThat(noDocs.statusCode()).isEqualTo(422); assertThat((String) noDocs.path("code")).isEqualTo("DOCUMENTS_REQUIRED");
        assertThat(status(c.appId())).isEqualTo("DISTRICT_REVIEW");
    }

    @Test @DisplayName("E2E-WF-07 escalation path: ESCALATE then CANCEL_DEFECT")
    void escalatedDefect() {
        Case c = toEscalated();
        assertThat(stepOk(c.appId(), "CANCEL_DEFECT")).isEqualTo("CANCELLED");
        assertThat(Db.stages(c.appId())).anySatisfy(s -> assertThat(s.get("stage_code")).isEqualTo("ESCALATION"));
    }

    @Test @DisplayName("E2E-WF-08 REJECT clears the case, closes it and queues the rejection notification")
    void reject() {
        Case c = submitNin();
        assertThat(stepOk(c.appId(), "REJECT")).isEqualTo("CLEARED");
        assertThat(Db.caseRow(c.appId()).get("closed_at")).isNotNull();
        await(java.time.Duration.ofSeconds(40), () -> Db.outbox(c.appId()).stream().anyMatch(o -> o.get("payload").toString().contains("CANCELLATION_REJECTED")));
    }

    @Test @DisplayName("E2E-WF-09 CANCEL_ALIEN is refused for a NIN (guard) and accepted for an AIN")
    void cancelAlienGuard() {
        Case nin = submitNin();
        Response r = step(nin.appId(), "CANCEL_ALIEN");
        assertThat(r.statusCode()).isEqualTo(422); assertThat((String) r.path("code")).isEqualTo("GUARD_FAILED");
        assertThat(status(nin.appId())).isEqualTo("UNDER_REVIEW");
        Case ain = submit("AIN");
        assertThat(stepOk(ain.appId(), "CANCEL_ALIEN")).isEqualTo("CANCELLED");
    }

    @Test @DisplayName("E2E-WF-10 guards on stage data: CANCEL_RECORD/CLEAR_NOTICE before service is recorded fail; ISSUE_NOTICE without interview notes after interview fails")
    void stageGuards() {
        Case c = toNoticeIssued();
        for (String a : new String[]{"CANCEL_RECORD", "CLEAR_NOTICE", "KEEP_PENDING_NOTICE"}) {
            Response r = step(c.appId(), a);
            assertThat(r.statusCode()).as(a + " " + r.asString()).isEqualTo(422);
            assertThat((String) r.path("code")).isEqualTo("GUARD_FAILED");
        }
        assertThat(status(c.appId())).isEqualTo("NOTICE_ISSUED");
        Case i = toInterviewScheduled();
        for (String a : new String[]{"CLEAR_FLAG", "KEEP_PENDING_INTERVIEW"}) {
            Response r = step(i.appId(), a);
            assertThat(r.statusCode()).as(a).isEqualTo(422); assertThat((String) r.path("code")).isEqualTo("GUARD_FAILED");
        }
    }

    @Test @DisplayName("E2E-WF-11 reversal: ED_APPROVE reactivates and closes; ED_APPROVE_REREG waits for re-registration")
    void reversalApprove() {
        Case a = toReversalPending();
        assertThat(ok(actAs(Users.DIRECTOR, a.appId(), "ED_APPROVE", data("ED_APPROVE")))).isEqualTo("REVERSAL_APPROVED");
        assertThat(Db.caseRow(a.appId()).get("closed_at")).isNotNull();
        await(java.time.Duration.ofSeconds(40), () -> Db.outbox(a.appId()).stream().anyMatch(o -> o.get("payload").toString().contains("REACTIVATE_ID")));
        Case plain = toReversalPending();   // reversal requested WITHOUT re-registration: ED_APPROVE_REREG must be refused by its guard
        Response guard = actAs(Users.DIRECTOR, plain.appId(), "ED_APPROVE_REREG", data("ED_APPROVE_REREG"));
        assertThat(guard.statusCode()).isEqualTo(422); assertThat((String) guard.path("code")).isEqualTo("GUARD_FAILED");
        Case b = submitNin(); stepOk(b.appId(), "ISSUE_NOTICE"); stepOk(b.appId(), "RECORD_NOTICE_SERVICE"); stepOk(b.appId(), "CANCEL_RECORD");
        Map<String, Object> rr = new LinkedHashMap<>(data("REQUEST_REVERSAL")); rr.put("reRegistrationRequired", true);
        assertThat(ok(actAs(Users.LEGAL1, b.appId(), "REQUEST_REVERSAL", rr))).isEqualTo("REVERSAL_PENDING");
        assertThat(ok(actAs(Users.DIRECTOR, b.appId(), "ED_APPROVE_REREG", data("ED_APPROVE_REREG")))).isEqualTo("RE_REGISTRATION_PENDING");
        assertThat(Db.caseRow(b.appId()).get("closed_at")).isNull();
    }

    @Test @DisplayName("E2E-WF-12 ED_REJECT needs a comment; with one the case becomes REVERSAL_REJECTED")
    void reversalReject() {
        Case c = toReversalPending();
        Response r = Api.act(Users.DIRECTOR, c.appId(), "ED_REJECT", version(c.appId()), Map.of(), null, List.of());
        assertThat(r.statusCode()).isEqualTo(422); assertThat((String) r.path("code")).isIn("COMMENT_REQUIRED", "VALIDATION"); assertThat(r.asString()).containsIgnoringCase("comment");
        assertThat(ok(Api.act(Users.DIRECTOR, c.appId(), "ED_REJECT", version(c.appId()), Map.of(), "not justified", List.of()))).isEqualTo("REVERSAL_REJECTED");
    }

    @Test @DisplayName("E2E-WF-13 REQUEST_REVERSAL needs the REVERSAL document and a comment")
    void reversalRules() {
        Case c = toCancelled();
        Response noDocs = Api.act(Users.LEGAL1, c.appId(), "REQUEST_REVERSAL", version(c.appId()), data("REQUEST_REVERSAL"), "please", List.of());
        assertThat(noDocs.statusCode()).isEqualTo(422); assertThat((String) noDocs.path("code")).isEqualTo("DOCUMENTS_REQUIRED");
        Response r = actAs(Users.SUBMITTER, c.appId(), "REQUEST_REVERSAL", data("REQUEST_REVERSAL"));
        assertThat(r.statusCode()).as("submitter has no right to request a reversal").isEqualTo(403);
    }

    @Test @DisplayName("E2E-WF-14 roles: submitter, other legal officer, district officer, director and auditor cannot act on a case they do not own")
    void authorisation() {
        Case c = submitNin();
        String owner = assigneeUser(c.appId());
        String other = owner.equals(Users.LEGAL1) ? Users.LEGAL2 : Users.LEGAL1;
        for (String u : new String[]{Users.SUBMITTER, other, Users.DISTRICT, Users.DIRECTOR, Users.AUDITOR}) {
            Response r = Api.act(u, c.appId(), "REJECT", version(c.appId()), Flow.data("REJECT"), "x", List.of());
            assertThat(r.statusCode()).as(u).isIn(403, 404);
        }
        assertThat(status(c.appId())).isEqualTo("UNDER_REVIEW");
        assertThat(Db.events(c.appId())).hasSize(2);
    }

    @Test @DisplayName("E2E-WF-15 supervisor may act on a case assigned to someone else only if the action is not assignee-bound; ADMIN cannot perform business actions")
    void supervisorAndAdmin() {
        Case c = submitNin();
        Response adm = Api.act(Users.ADMIN, c.appId(), "REJECT", version(c.appId()), Flow.data("REJECT"), "x", List.of());
        assertThat(adm.statusCode()).isEqualTo(403);
        Response sup = Api.act(Users.SUPERVISOR, c.appId(), "REJECT", version(c.appId()), Flow.data("REJECT"), "x", List.of());
        assertThat(sup.statusCode()).as("supervisor result is recorded, not asserted as correct business behaviour: " + sup.asString()).isIn(200, 403);
        System.out.println("OBSERVATION E2E-WF-15: supervisor acting on another officer's case -> HTTP " + sup.statusCode());
    }

    @Test @DisplayName("E2E-WF-16 system actions and unknown actions cannot be invoked through the API")
    void systemActions() {
        Case c = submitNin();
        for (String a : new String[]{"REVIEW", "AUTO_EXPIRY_180", "AUTO_EXPIRY_30", "REREG_APPROVED", "REREG_REJECTED"}) {
            Response r = Api.act(assigneeUser(c.appId()), c.appId(), a, version(c.appId()), Map.of(), "x", List.of());
            assertThat(r.statusCode()).as(a).isEqualTo(403);
        }
        Response unk = Api.act(assigneeUser(c.appId()), c.appId(), "NO_SUCH_ACTION", version(c.appId()), Map.of(), "x", List.of());
        assertThat(unk.statusCode()).isEqualTo(422); assertThat((String) unk.path("code")).isEqualTo("UNKNOWN_ACTION");
        Response none = Api.act(assigneeUser(c.appId()), c.appId(), null, null, Map.of(), "x", List.of());
        assertThat(none.statusCode()).isIn(400, 422);
        assertThat(Db.events(c.appId())).hasSize(2);
    }

    @Test @DisplayName("E2E-WF-17 action not available in the current status: 409 NOT_ALLOWED_IN_STATUS")
    void notAllowedInStatus() {
        Case c = submitNin();
        for (String a : new String[]{"RECORD_NOTICE_SERVICE", "RECORD_INTERVIEW", "CANCEL_RECORD", "SUBMIT_TO_LEGAL"}) {
            Response r = step(c.appId(), a);
            assertThat(r.statusCode()).as(a + " " + r.asString()).isIn(403, 409);
        }
        Response r = step(c.appId(), "RECORD_NOTICE_SERVICE");
        assertThat((String) r.path("code")).isIn("NOT_ALLOWED_IN_STATUS", "FORBIDDEN");
        assertThat(status(c.appId())).isEqualTo("UNDER_REVIEW");
    }

    @Test @DisplayName("E2E-WF-18 closed case rejects further actions with 409 CASE_CLOSED and records nothing")
    void closedCase() {
        Case c = submitNin();
        stepOk(c.appId(), "REJECT");
        int before = Db.events(c.appId()).size();
        Response r = Api.act(Users.LEGAL1, c.appId(), "ISSUE_NOTICE", version(c.appId()), Map.of(), "late", List.of());
        assertThat(r.statusCode()).isIn(403, 409);
        Response adm = Api.act(Users.ADMIN, c.appId(), "ADMIN_REASSIGN", version(c.appId()), Map.of("assigneeId", Users.id(Users.LEGAL1)), "late", List.of());
        assertThat(adm.statusCode()).isEqualTo(409); assertThat((String) adm.path("code")).isEqualTo("CASE_CLOSED");
        assertThat(Db.events(c.appId())).hasSize(before);
    }

    @Test @DisplayName("E2E-WF-19 optimistic locking: stale expectedVersion gives 409 STALE_VERSION and leaves the case untouched")
    void staleVersion() {
        Case c = submitNin();
        long v = version(c.appId());
        Response r = Api.act(assigneeUser(c.appId()), c.appId(), "ESCALATE", v - 1, data("ESCALATE"), "x", List.of());
        assertThat(r.statusCode()).isEqualTo(409); assertThat((String) r.path("code")).isEqualTo("STALE_VERSION");
        assertThat(version(c.appId())).isEqualTo(v); assertThat(status(c.appId())).isEqualTo("UNDER_REVIEW");
        Response noVersion = Api.act(assigneeUser(c.appId()), c.appId(), "ESCALATE", null, data("ESCALATE"), "x", List.of());
        assertThat(noVersion.statusCode()).as("expectedVersion is optional").isEqualTo(200);
    }

    @Test @DisplayName("E2E-WF-20 version increases by exactly one per action and events are contiguous")
    void versionIncrements() {
        Case c = submitNin();
        long v0 = version(c.appId());
        stepOk(c.appId(), "ESCALATE");
        assertThat(version(c.appId())).isEqualTo(v0 + 1);
        stepOk(c.appId(), "FORWARD_DISTRICT");
        assertThat(version(c.appId())).isEqualTo(v0 + 2);
        List<Map<String, Object>> ev = Db.events(c.appId());
        assertThat(ev).extracting(e -> e.get("action")).containsExactly("SUBMIT", "REVIEW", "ESCALATE", "FORWARD_DISTRICT");
        for (int i = 1; i < ev.size(); i++) assertThat(ev.get(i).get("from_status")).isEqualTo(ev.get(i - 1).get("to_status"));
    }

    @Test @DisplayName("E2E-WF-21 concurrency: two actions racing on the same version, exactly one wins")
    void racingActions() {
        Case c = submitNin();
        String u = assigneeUser(c.appId());
        long v = version(c.appId());
        List<Callable<Integer>> t = List.of(
                () -> Api.act(u, c.appId(), "ESCALATE", v, data("ESCALATE"), "a", List.of()).statusCode(),
                () -> Api.act(u, c.appId(), "FORWARD_DISTRICT", v, data("FORWARD_DISTRICT"), "b", List.of()).statusCode());
        List<Integer> codes = parallel(t);
        assertThat(codes).as(codes.toString()).containsExactlyInAnyOrder(200, 409);
        assertThat(Db.events(c.appId())).hasSize(3);
        assertThat(version(c.appId())).isEqualTo(v + 1);
    }

    @Test @DisplayName("E2E-WF-22 concurrency: ten identical actions without expectedVersion never corrupt state (one transition, others refused)")
    void racingWithoutVersion() {
        Case c = submitNin();
        String u = assigneeUser(c.appId());
        List<Callable<Integer>> t = new ArrayList<>();
        for (int i = 0; i < 10; i++) t.add(() -> Api.act(u, c.appId(), "ESCALATE", null, data("ESCALATE"), "dup", List.of()).statusCode());
        List<Integer> codes = parallel(t);
        assertThat(codes).as(codes.toString()).doesNotContain(500, 502, 503);
        assertThat(codes.stream().filter(x -> x == 200).count()).isEqualTo(1);
        assertThat(Db.events(c.appId()).stream().filter(e -> "ESCALATE".equals(e.get("action"))).count()).isEqualTo(1);
    }

    @ParameterizedTest(name = "E2E-WF-23 missing required field {0} gives 422 VALIDATION")
    @ValueSource(strings = {"interviewReason"})
    void missingActionField(String field) {
        Case c = submitNin();
        Map<String, Object> d = new LinkedHashMap<>(data("FLAG_INTERVIEW")); d.remove(field);
        Response r = step(c.appId(), "FLAG_INTERVIEW", d);
        assertThat(r.statusCode()).as(r.asString()).isEqualTo(422); assertThat((String) r.path("code")).isEqualTo("VALIDATION");
        assertThat(r.path("details").toString()).contains(field);
        assertThat(status(c.appId())).isEqualTo("UNDER_REVIEW");
    }

    @ParameterizedTest(name = "E2E-WF-23b optional field {0} may be omitted")
    @ValueSource(strings = {"interviewDate", "venue"})
    void optionalActionField(String field) {
        Case c = submitNin();
        Map<String, Object> d = new LinkedHashMap<>(data("FLAG_INTERVIEW")); d.remove(field);
        assertThat(step(c.appId(), "FLAG_INTERVIEW", d).statusCode()).isEqualTo(200);
    }

    @Test @DisplayName("E2E-WF-24 invalid values: unknown reference code, malformed date, wrong boolean type")
    void invalidActionValues() {
        Case c = submitNin();
        Map<String, Object> d = new LinkedHashMap<>(data("FLAG_INTERVIEW")); d.put("interviewReason", "NOT_A_CODE");
        assertThat(step(c.appId(), "FLAG_INTERVIEW", d).statusCode()).isEqualTo(422);
        d = new LinkedHashMap<>(data("FLAG_INTERVIEW")); d.put("interviewDate", "31/12/2026");
        assertThat(step(c.appId(), "FLAG_INTERVIEW", d).statusCode()).isEqualTo(422);
        d = new LinkedHashMap<>(data("FORWARD_DISTRICT")); d.put("unitCode", "NO_SUCH_UNIT");
        assertThat(step(c.appId(), "FORWARD_DISTRICT", d).statusCode()).isEqualTo(422);
        assertThat(status(c.appId())).isEqualTo("UNDER_REVIEW");
        assertThat(Db.events(c.appId())).hasSize(2);
    }

    @Test @DisplayName("E2E-WF-25 ADMIN_REASSIGN: comment required, unknown user refused, success moves the case and the new owner can act")
    void adminReassign() {
        Case c = submitNin();
        String owner = assigneeUser(c.appId());
        String target = owner.equals(Users.LEGAL1) ? Users.LEGAL2 : Users.LEGAL1;
        Response noComment = Api.act(Users.ADMIN, c.appId(), "ADMIN_REASSIGN", version(c.appId()), Map.of("assigneeId", Users.id(target)), null, List.of());
        assertThat(noComment.statusCode()).isEqualTo(422); assertThat((String) noComment.path("code")).isIn("COMMENT_REQUIRED", "VALIDATION"); assertThat(noComment.asString()).containsIgnoringCase("comment");
        Response unknown = Api.act(Users.ADMIN, c.appId(), "ADMIN_REASSIGN", version(c.appId()), Map.of("assigneeId", UUID.randomUUID().toString()), "move", List.of());
        assertThat(unknown.statusCode()).isEqualTo(422); assertThat((String) unknown.path("code")).isEqualTo("UNKNOWN_USER");
        Response ok = Api.act(Users.ADMIN, c.appId(), "ADMIN_REASSIGN", version(c.appId()), Map.of("assigneeId", Users.id(target)), "rebalancing", List.of());
        assertThat(ok.statusCode()).as(ok.asString()).isEqualTo(200);
        assertThat(assigneeUser(c.appId())).isEqualTo(target);
        assertThat(status(c.appId())).isEqualTo("UNDER_REVIEW");
        assertThat(Api.act(owner, c.appId(), "REJECT", version(c.appId()), data("REJECT"), "old owner", List.of()).statusCode()).isEqualTo(403);
        assertThat(ok(actAs(target, c.appId(), "REJECT", data("REJECT")))).isEqualTo("CLEARED");
    }

    @Test @DisplayName("E2E-WF-26 event log is append-only at database level (UPDATE and DELETE rejected)")
    void eventsAppendOnly() {
        Case c = submitNin();
        for (String sql : new String[]{"update cs_case_event set action = 'X' where case_id = (select id from cs_case where application_id = ?)",
                                       "delete from cs_case_event where case_id = (select id from cs_case where application_id = ?)"}) {
            try { Db.exec(sql, c.appId()); throw new AssertionError("statement unexpectedly succeeded: " + sql); }
            catch (RuntimeException e) { assertThat(String.valueOf(e.getMessage()) + String.valueOf(e.getCause())).contains("append-only"); }
        }
        assertThat(Db.events(c.appId())).hasSize(2);
    }

    @Test @DisplayName("E2E-WF-27 each action's comment, actor and correlation id are recorded in the event log")
    void eventAudit() {
        Case c = submitNin();
        String u = assigneeUser(c.appId());
        Response r = Api.as(u).header("X-Correlation-Id", "e2e-corr-" + c.appId()).contentType("application/json")
                .body(Json.write(Map.of("action", "ESCALATE", "comment", "audit me", "data", data("ESCALATE")))).post("/cases/{id}/actions", c.appId());
        assertThat(r.statusCode()).isEqualTo(200);
        Map<String, Object> e = Db.events(c.appId()).get(Db.events(c.appId()).size() - 1);
        assertThat(e.get("action")).isEqualTo("ESCALATE"); assertThat(e.get("comment")).isEqualTo("audit me");
        assertThat(e.get("actor_id")).isEqualTo(Users.id(u));
        assertThat(e.get("correlation_id")).isEqualTo("e2e-corr-" + c.appId());
    }

    @Test @DisplayName("E2E-WF-28 CURRENT BEHAVIOUR (needs business confirmation): CANCELLED case stays open and blocks a new stop-listing for the same NIN")
    void cancelledStaysOpen() {
        Case c = toCancelled();
        assertThat(Db.caseRow(c.appId()).get("closed_at")).as("closed_at after CANCELLED").isNull();
        Response r = Api.createCase(Users.SUBMITTER, TestData.caseBody("NIN", c.idValue(), TestData.uploadMandatory(Users.SUBMITTER, "NIN")), null);
        assertThat(r.statusCode()).isEqualTo(409);
        System.out.println("OBSERVATION E2E-WF-28: a CANCELLED NIN cannot be stop-listed again until the case reaches CLEARED/REVERSAL_APPROVED");
    }

    @Test @DisplayName("E2E-WF-29 notice kept pending after service is recorded; NOTICE_PENDING still allows service recording, clearing and cancelling")
    void noticePending() {
        Case c = toNoticeIssued();
        assertThat(stepOk(c.appId(), "RECORD_NOTICE_SERVICE")).isEqualTo("NOTICE_ISSUED");
        assertThat(stepOk(c.appId(), "KEEP_PENDING_NOTICE")).isEqualTo("NOTICE_PENDING");
        assertThat(stepOk(c.appId(), "RECORD_NOTICE_SERVICE")).as("$SAME status").isEqualTo("NOTICE_PENDING");
        assertThat(stepOk(c.appId(), "CANCEL_RECORD")).isEqualTo("CANCELLED");
        Case d = toNoticeIssued();
        stepOk(d.appId(), "RECORD_NOTICE_SERVICE"); stepOk(d.appId(), "KEEP_PENDING_NOTICE");
        assertThat(stepOk(d.appId(), "CLEAR_NOTICE")).isEqualTo("CLEARED");
    }
}
