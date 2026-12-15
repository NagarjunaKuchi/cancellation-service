package ug.go.nira.cancellation.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import io.restassured.response.Response;
import java.util.*;
import org.junit.jupiter.api.*;
import ug.go.nira.cancellation.e2e.support.*;

/** Administration: workflow versions (validate, draft, copy, publish) and reference data. Publishing adds a new ACTIVE version with the same definition. */
@Tag("admin")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AdminE2E extends BaseE2E {

    @SuppressWarnings("unchecked")
    private static Map<String, Object> activeDef() { return Api.as(Users.ADMIN).get("/workflow").as(Map.class); }

    private static Response post(String user, String path, Object body) { return Api.as(user).contentType("application/json").body(Json.write(body)).post(path); }

    @Test @Order(1) @DisplayName("E2E-ADM-01 admin-only endpoints refuse every other role and anonymous callers")
    void adminOnly() {
        for (String u : new String[]{Users.SUBMITTER, Users.LEGAL1, Users.SUPERVISOR, Users.DISTRICT, Users.DIRECTOR, Users.AUDITOR}) {
            assertThat(Api.as(u).get("/admin/workflow/versions").statusCode()).as(u).isEqualTo(403);
            assertThat(post(u, "/admin/workflow/validate", activeDef()).statusCode()).as(u).isEqualTo(403);
            assertThat(post(u, "/admin/workflow/drafts", activeDef()).statusCode()).as(u).isEqualTo(403);
            assertThat(post(u, "/admin/workflow/1/publish", Map.of()).statusCode()).as(u).isEqualTo(403);
            assertThat(Api.as(u).contentType("application/json").body("{\"label\":\"x\"}").put("/admin/ref-data/E_TYPE_TEST/X").statusCode()).as(u).isEqualTo(403);
        }
        assertThat(Api.anon().get("/admin/workflow/versions").statusCode()).isEqualTo(401);
    }

    @Test @Order(2) @DisplayName("E2E-ADM-02 versions list: exactly one ACTIVE version, newest first")
    void versions() {
        List<Map<String, Object>> v = Api.as(Users.ADMIN).get("/admin/workflow/versions").jsonPath().getList("$");
        assertThat(v.stream().filter(x -> "ACTIVE".equals(x.get("state"))).count()).isEqualTo(1);
        List<Integer> nums = v.stream().map(x -> ((Number) x.get("version")).intValue()).toList();
        assertThat(nums).isSortedAccordingTo(Comparator.reverseOrder());
        assertThat(Db.count("select count(*) from cs_workflow_config where state = 'ACTIVE'")).isEqualTo(1);
    }

    @Test @Order(3) @DisplayName("E2E-ADM-03 validate accepts the active definition and reports errors for broken ones, without persisting anything")
    void validate() {
        long before = Db.count("select count(*) from cs_workflow_config");
        Response ok = post(Users.ADMIN, "/admin/workflow/validate", activeDef());
        assertThat(ok.statusCode()).isEqualTo(200); assertThat(ok.<List<Object>>path("errors")).isEmpty();
        assertThat(post(Users.ADMIN, "/admin/workflow/validate", Map.of()).<List<Object>>path("errors")).isNotEmpty();
        Map<String, Object> broken = new LinkedHashMap<>(activeDef());
        @SuppressWarnings("unchecked") List<Map<String, Object>> actions = new ArrayList<>((List<Map<String, Object>>) broken.get("actions"));
        Map<String, Object> a = new LinkedHashMap<>(actions.get(1)); a.put("to", "NO_SUCH_STATUS"); actions.set(1, a); broken.put("actions", actions);
        Response bad = post(Users.ADMIN, "/admin/workflow/validate", broken);
        assertThat(bad.statusCode()).isEqualTo(200); assertThat(bad.<List<String>>path("errors").toString()).contains("NO_SUCH_STATUS");
        assertThat(Db.count("select count(*) from cs_workflow_config")).isEqualTo(before);
    }

    @Test @Order(4) @DisplayName("E2E-ADM-04 saving an invalid draft is refused with INVALID_WORKFLOW and creates no version")
    void invalidDraft() {
        long before = Db.count("select count(*) from cs_workflow_config");
        Map<String, Object> broken = new LinkedHashMap<>(activeDef()); @SuppressWarnings("unchecked") List<Map<String, Object>> acts = new ArrayList<>((List<Map<String, Object>>) broken.get("actions"));
        Map<String, Object> a1 = new LinkedHashMap<>(acts.get(1)); a1.put("to", "NO_SUCH_STATUS"); acts.set(1, a1); broken.put("actions", acts);
        Response r = post(Users.ADMIN, "/admin/workflow/drafts", broken);
        assertThat(r.statusCode()).as(r.asString()).isEqualTo(422); assertThat((String) r.path("code")).isEqualTo("INVALID_WORKFLOW");
        assertThat(Db.count("select count(*) from cs_workflow_config")).isEqualTo(before);
    }

    @Test @Order(4) @DisplayName("E2E-ADM-04b OBSERVATION: a definition with no queues passes validation (nobody could then work any case)")
    void emptyQueuesAccepted() {
        Map<String, Object> d = new LinkedHashMap<>(activeDef()); d.put("queues", List.of());
        Response r = post(Users.ADMIN, "/admin/workflow/validate", d);
        System.out.println("OBSERVATION E2E-ADM-04b: validate(queues=[]) errors=" + r.path("errors") + " warnings=" + r.path("warnings"));
        assertThat(r.statusCode()).isEqualTo(200);
    }

    @Test @Order(5) @DisplayName("E2E-ADM-05 publish rules: unknown version 404, non-draft 409 NOT_A_DRAFT")
    void publishRules() {
        assertThat(post(Users.ADMIN, "/admin/workflow/99999/publish", Map.of()).statusCode()).isEqualTo(404);
        int active = ((Number) Db.one("select version from cs_workflow_config where state = 'ACTIVE'").get("version")).intValue();
        Response r = post(Users.ADMIN, "/admin/workflow/" + active + "/publish", Map.of());
        assertThat(r.statusCode()).isEqualTo(409); assertThat((String) r.path("code")).isEqualTo("NOT_A_DRAFT");
        assertThat(post(Users.ADMIN, "/admin/workflow/99999/copy-to-draft", Map.of()).statusCode()).isEqualTo(404);
    }

    @Test @Order(6) @DisplayName("E2E-ADM-06 publishing a copy: cases created earlier stay pinned to their version, new cases use the new one, both keep working")
    void publishPinning() {
        Flow.Case old = Flow.submitNin();
        int oldVersion = ((Number) Db.caseRow(old.appId()).get("workflow_version")).intValue();
        int active = ((Number) Db.one("select version from cs_workflow_config where state = 'ACTIVE'").get("version")).intValue();
        assertThat(oldVersion).isLessThanOrEqualTo(active);
        Response copy = post(Users.ADMIN, "/admin/workflow/" + active + "/copy-to-draft", Map.of());
        assertThat(copy.statusCode()).as(copy.asString()).isEqualTo(200);
        int draft = copy.path("version");
        assertThat(Db.one("select state from cs_workflow_config where version = ?", draft).get("state")).isEqualTo("DRAFT");
        Response pub = post(Users.ADMIN, "/admin/workflow/" + draft + "/publish", Map.of());
        assertThat(pub.statusCode()).as(pub.asString()).isEqualTo(200); assertThat((Integer) pub.path("active")).isEqualTo(draft);
        assertThat(Db.count("select count(*) from cs_workflow_config where state = 'ACTIVE'")).isEqualTo(1);
        assertThat(Db.one("select state from cs_workflow_config where version = ?", active).get("state")).isEqualTo("RETIRED");
        Flow.Case fresh = Flow.submitNin();      // the active definition is cached for 5 s, so allow for it
        await(java.time.Duration.ofSeconds(15), () -> ((Number) Db.caseRow(Flow.submitNin().appId()).get("workflow_version")).intValue() == draft);
        assertThat(((Number) Db.caseRow(old.appId()).get("workflow_version")).intValue()).as("old case stays pinned").isEqualTo(oldVersion);
        assertThat(Flow.stepOk(old.appId(), "REJECT")).as("pinned case still progresses").isEqualTo("CLEARED");
        assertThat(Flow.stepOk(fresh.appId(), "REJECT")).isEqualTo("CLEARED");
    }

    @Test @Order(7) @DisplayName("E2E-ADM-07 reference data upsert: create, read back, update, deactivate; validation of type, code and label")
    void refDataUpsert() {
        String put = "/admin/ref-data/E_TYPE_TEST/E2E_ONE";
        Map<String, Object> body = new LinkedHashMap<>(Map.of("label", "First", "active", true, "sortOrder", 1, "meta", Map.of("k", "v")));
        assertThat(Api.as(Users.ADMIN).contentType("application/json").body(Json.write(body)).put(put).statusCode()).isIn(200, 204);
        assertThat(Api.refData(Users.SUBMITTER, "E_TYPE_TEST")).extracting(m -> m.get("code")).contains("E2E_ONE");
        body.put("label", "Renamed");
        Api.as(Users.ADMIN).contentType("application/json").body(Json.write(body)).put(put).then().statusCode(org.hamcrest.Matchers.anyOf(org.hamcrest.Matchers.is(200), org.hamcrest.Matchers.is(204)));
        assertThat(Db.one("select label from cs_ref_data where type = 'E_TYPE_TEST' and code = 'E2E_ONE'").get("label")).isEqualTo("Renamed");
        body.put("active", false);
        Api.as(Users.ADMIN).contentType("application/json").body(Json.write(body)).put(put);
        assertThat(Api.refData(Users.SUBMITTER, "E_TYPE_TEST")).extracting(m -> m.get("code")).doesNotContain("E2E_ONE");
        assertThat(Api.as(Users.ADMIN).contentType("application/json").body("{\"label\":\"\"}").put(put).statusCode()).isEqualTo(422);
        assertThat(Api.as(Users.ADMIN).contentType("application/json").body("{\"label\":\"x\"}").put("/admin/ref-data/lower_case/X").statusCode()).isEqualTo(422);
        assertThat(Api.as(Users.ADMIN).contentType("application/json").body("{\"label\":\"x\"}").put("/admin/ref-data/E_TYPE_TEST/bad code").statusCode()).isIn(400, 404, 422);
        assertThat(Api.as(Users.ADMIN).contentType("application/json").body("not json").put(put).statusCode()).isEqualTo(400);
    }

    @Test @Order(8) @DisplayName("E2E-ADM-08 ref-data list for an unknown type is empty, not an error")
    void unknownType() {
        Response r = Api.as(Users.SUBMITTER).get("/ref-data/NO_SUCH_TYPE");
        assertThat(r.statusCode()).isEqualTo(200); assertThat(r.jsonPath().getList("$")).isEmpty();
    }
}
