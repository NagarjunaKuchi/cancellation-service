package ug.go.nira.cancellation.e2e.support;

import static org.assertj.core.api.Assertions.assertThat;

import io.restassured.response.Response;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Drives a case through the real workflow over HTTP, acting as the user the case is assigned to. */
public final class Flow {
    private Flow() {}

    public record Case(String appId, String idType, String idValue) {}

    /** Document stage that must be supplied with an action (from the seeded workflow's documentStage). */
    private static final Map<String, String> ACTION_DOC_STAGE = Map.of(
            "SUBMIT_TO_LEGAL", "DISTRICT", "RECORD_INTERVIEW", "INTERVIEW", "REQUEST_REVERSAL", "REVERSAL");

    public static Case submit(String idType) {
        Map<String, Object> body = TestData.caseBody(idType, "NIN".equals(idType) ? TestData.nin() : TestData.ain(),
                TestData.uploadMandatory(Users.SUBMITTER, idType));
        Response r = Api.createCase(Users.SUBMITTER, body, null);
        assertThat(r.statusCode()).as(r.asString()).isEqualTo(201);
        assertThat((String) r.path("status")).isEqualTo("UNDER_REVIEW");
        return new Case(r.path("applicationId"), idType, (String) body.get("idValue"));
    }

    public static Case submitNin() { return submit("NIN"); }

    public static long version(String appId) { return ((Number) Api.detail(Users.ADMIN, appId).path("header.version")).longValue(); }
    public static String status(String appId) { return Api.detail(Users.ADMIN, appId).path("header.status"); }
    public static String assigneeUser(String appId) { return Users.byId(Api.detail(Users.ADMIN, appId).path("header.assignedToId")); }

    /** Minimal valid form data for an action, using reference values read from the running service. */
    public static Map<String, Object> data(String action) {
        Map<String, Object> d = new LinkedHashMap<>();
        switch (action) {
            case "FLAG_INTERVIEW" -> { d.put("interviewReason", Api.firstRef("INTERVIEW_REASON")); d.put("interviewDate", LocalDate.now().plusDays(7).toString()); d.put("venue", "HQ Room 1"); }
            case "FORWARD_DISTRICT" -> d.put("unitCode", "DISTRICT_1");
            case "ESCALATE" -> d.put("escalationReason", Api.firstRef("ESCALATION_REASON"));
            case "CANCEL_ALIEN" -> { d.put("cancelReason", Api.firstRef("ALIEN_CANCEL_REASON")); d.put("cardSurrender", Api.firstRef("CARD_SURRENDER")); }
            case "CANCEL_DEFECT" -> { d.put("defectReason", Api.firstRef("DEFECT_REASON")); d.put("cardSurrender", Api.firstRef("CARD_SURRENDER")); }
            case "REJECT" -> d.put("rejectionReason", Api.firstRef("REJECTION_REASON"));
            case "RECORD_NOTICE_SERVICE" -> d.put("served", true);
            case "RECORD_INTERVIEW" -> { d.put("appeared", true); d.put("interviewDate", LocalDate.now().toString()); d.put("notes", "Interview held - e2e"); }
            case "REQUEST_REVERSAL" -> { d.put("reversalReason", Api.firstRef("REVERSAL_REASON")); d.put("reRegistrationRequired", false); }
            default -> { }
        }
        return d;
    }

    /** Performs an action as an explicit user. Attaches mandatory documents of the action's stage automatically. */
    public static Response actAs(String user, String appId, String action, Map<String, Object> data) {
        List<String> docs = new ArrayList<>();
        String stage = ACTION_DOC_STAGE.get(action);
        if (stage != null) for (String c : TestData.mandatoryDocs(stage, "NIN")) docs.add(Api.uploadOk(user, c));
        return Api.act(user, appId, action, version(appId), data, "e2e " + action, docs);
    }

    /** Performs an action as the case's assignee (or the given user if the action is not assignee-bound). */
    public static Response step(String appId, String action, Map<String, Object> data) { return actAs(assigneeUser(appId), appId, action, data); }
    public static Response step(String appId, String action) { return step(appId, action, data(action)); }

    public static String ok(Response r) {
        assertThat(r.statusCode()).as(r.asString()).isEqualTo(200);
        return r.path("status");
    }

    public static String stepOk(String appId, String action) { return ok(step(appId, action)); }

    // ---- canned paths: each returns the case after reaching the named status ----
    public static Case toInterviewScheduled() { Case c = submitNin(); assertThat(stepOk(c.appId(), "FLAG_INTERVIEW")).isEqualTo("INTERVIEW_SCHEDULED"); return c; }
    public static Case toNoticeIssued() { Case c = submitNin(); assertThat(stepOk(c.appId(), "ISSUE_NOTICE")).isEqualTo("NOTICE_ISSUED"); return c; }
    public static Case toDistrictReview() { Case c = submitNin(); assertThat(stepOk(c.appId(), "FORWARD_DISTRICT")).isEqualTo("DISTRICT_REVIEW"); return c; }
    public static Case toEscalated() { Case c = submitNin(); assertThat(stepOk(c.appId(), "ESCALATE")).isEqualTo("ESCALATED"); return c; }
    public static Case toCancelled() {
        Case c = toNoticeIssued();
        assertThat(stepOk(c.appId(), "RECORD_NOTICE_SERVICE")).isEqualTo("NOTICE_ISSUED");
        assertThat(stepOk(c.appId(), "CANCEL_RECORD")).isEqualTo("CANCELLED");
        return c;
    }
    public static Case toReversalPending() {
        Case c = toCancelled();
        assertThat(ok(actAs(Users.LEGAL1, c.appId(), "REQUEST_REVERSAL", data("REQUEST_REVERSAL")))).isEqualTo("REVERSAL_PENDING");
        return c;
    }
}
