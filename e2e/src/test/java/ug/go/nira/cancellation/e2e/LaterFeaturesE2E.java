package ug.go.nira.cancellation.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ug.go.nira.cancellation.e2e.support.*;

/**
 * Behaviour added after the first version of this suite: the BRD gap fixes (district referral returns to the officer who sent it,
 * cases wait for an officer instead of failing, the owner follows a reassignment), the readable creator name, and the
 * object-store key layout of documents.
 *
 * Not covered here: the CLEAR_STOPLIST hook (no action of the seeded workflow uses it, so it cannot be reached through the API without
 * publishing a different workflow; it is unit-tested in the service) and the NIRA ID Repository adapter (the stack runs the log-only stubs).
 */
@Tag("functional")
class LaterFeaturesE2E extends BaseE2E {

    @Test @DisplayName("E2E-GAP-01 a district referral returns to the officer who sent it (the supervisor), not to the case owner")
    void districtReturnsToReferrer() {
        Flow.Case c = Flow.submitNin();
        String owner = Flow.assigneeUser(c.appId());
        assertThat(Flow.stepOk(c.appId(), "ESCALATE")).isEqualTo("ESCALATED");
        assertThat(Flow.assigneeUser(c.appId())).as("escalated cases go to a supervisor").isEqualTo(Users.SUPERVISOR);
        assertThat(Flow.stepOk(c.appId(), "FORWARD_DISTRICT")).isEqualTo("DISTRICT_REVIEW");
        assertThat(Flow.assigneeUser(c.appId())).isEqualTo(Users.DISTRICT);
        assertThat(Flow.ok(Flow.actAs(Users.DISTRICT, c.appId(), "SUBMIT_TO_LEGAL", Flow.data("SUBMIT_TO_LEGAL")))).isEqualTo("DISTRICT_REVIEW_COMPLETED");
        Map<String, Object> row = Db.caseRow(c.appId());
        assertThat(row.get("assigned_to_id")).as("back to the referrer").isEqualTo(Users.id(Users.SUPERVISOR));
        assertThat(row.get("owner_id")).as("the owning Legal Officer does not change").isEqualTo(Users.id(owner));
    }

    @Test @DisplayName("E2E-GAP-02 a district referral sent by the owner returns to the owner")
    void districtReturnsToOwnerWhenOwnerSent() {
        Flow.Case c = Flow.toDistrictReview();
        String owner = (String) Db.caseRow(c.appId()).get("owner_id");
        assertThat(Flow.ok(Flow.actAs(Users.DISTRICT, c.appId(), "SUBMIT_TO_LEGAL", Flow.data("SUBMIT_TO_LEGAL")))).isEqualTo("DISTRICT_REVIEW_COMPLETED");
        assertThat(Db.caseRow(c.appId()).get("assigned_to_id")).isEqualTo(owner);
    }

    @Test @DisplayName("E2E-GAP-03 a case that is waiting for an officer is given to the next active officer by the background job, and the event log shows it")
    void waitingCaseIsPickedUp() {
        Flow.Case c = Flow.submitNin();
        // What a case looks like when nobody of its role was active at the time: no assignee, the role still set. Simulated in the database.
        Db.exec("update cs_case set assigned_to_id = null, assigned_to_name = null, assigned_at = null where application_id = ?", c.appId());
        assertThat(Db.caseRow(c.appId()).get("assigned_to_id")).isNull();
        await(Duration.ofSeconds(90), () -> Db.caseRow(c.appId()).get("assigned_to_id") != null);
        Map<String, Object> row = Db.caseRow(c.appId());
        assertThat(row.get("assigned_to_id")).isIn(Users.id(Users.LEGAL1), Users.id(Users.LEGAL2));
        assertThat(row.get("status")).as("status is not changed by the pickup").isEqualTo("UNDER_REVIEW");
        assertThat(Db.events(c.appId())).extracting(e -> e.get("action")).contains("AUTO_ASSIGN");
        assertThat(Db.events(c.appId())).filteredOn(e -> "AUTO_ASSIGN".equals(e.get("action")))
                .allSatisfy(e -> assertThat(String.valueOf(e.get("actor_id"))).as("a system actor, not a person").doesNotMatch("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"));
    }

    @Test @DisplayName("E2E-GAP-04 an assigned case is not touched by the pickup job")
    void assignedCaseIsLeftAlone() throws Exception {
        Flow.Case c = Flow.submitNin();
        Object before = Db.caseRow(c.appId()).get("assigned_to_id");
        int events = Db.events(c.appId()).size();
        Thread.sleep(25_000);          // more than two pickup cycles
        assertThat(Db.caseRow(c.appId()).get("assigned_to_id")).isEqualTo(before);
        assertThat(Db.events(c.appId())).hasSize(events);
    }

    @Test @DisplayName("E2E-GAP-05 the creator's readable name is stored with the case, next to the creator id")
    void createdByName() {
        Flow.Case c = Flow.submitNin();
        Map<String, Object> row = Db.caseRow(c.appId());
        assertThat(row.get("created_by")).isEqualTo(Users.id(Users.SUBMITTER));
        String name = Api.as(Users.SUBMITTER).get("/me").path("name");
        assertThat(name).isNotBlank();
        assertThat(row.get("created_by_name")).isEqualTo(name);
    }

    @Test @DisplayName("E2E-DOC-12 a document is stored under staged/<id> until the case exists, then moved to cases/<case id>/<document id> and still downloads")
    void documentKeyMovesWithTheCase() {
        String id = Api.uploadOk(Users.SUBMITTER, "SUBMISSION|SUPPORTING_EVIDENCE");
        assertThat(Db.one("select object_key, state from cs_document where id = ?::uuid", id).get("object_key").toString()).matches("staged/[0-9a-f-]{36}");
        Flow.Case c = Flow.submitNin();
        List<Map<String, Object>> docs = Db.documents(c.appId());
        assertThat(docs).isNotEmpty();
        String caseId = Db.caseRow(c.appId()).get("id").toString();
        assertThat(docs).allSatisfy(d -> {
            assertThat(d.get("state")).isEqualTo("ATTACHED");
            assertThat(d.get("object_key").toString()).isEqualTo("cases/" + caseId + "/" + d.get("id"));
        });
        String owner = Flow.assigneeUser(c.appId());
        assertThat(Api.as(owner).get("/documents/{id}/content", docs.get(0).get("id").toString()).statusCode()).isEqualTo(200);
    }
}
