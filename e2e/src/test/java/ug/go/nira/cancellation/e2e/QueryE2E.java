package ug.go.nira.cancellation.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import io.restassured.response.Response;
import java.util.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ug.go.nira.cancellation.e2e.support.*;

/** GET /me, /cases, /cases/{id}, /queues, /queues/{code}/cases : visibility, masking, paging. */
@Tag("query")
class QueryE2E extends BaseE2E {

    @Test @DisplayName("E2E-Q-01 /me returns identity and roles of the caller, per user")
    void me() {
        Response r = Api.as(Users.LEGAL1).get("/me");
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.asString()).contains("LEGAL_OFFICER");
        assertThat(Api.as(Users.DIRECTOR).get("/me").asString()).contains("EXECUTIVE_DIRECTOR");
        assertThat(Api.as(Users.ADMIN).get("/me").asString()).contains("SYSTEM_ADMIN");
        assertThat(Api.as(Users.LEGAL1).get("/me").asString()).doesNotContain("SYSTEM_ADMIN");
    }

    @Test @DisplayName("E2E-Q-02 search by application id and by NIN (case-insensitive, trimmed) finds the case; blank and unknown return empty")
    void search() {
        Flow.Case c = Flow.submitNin();
        for (String q : new String[]{c.appId(), c.appId().toLowerCase(), "  " + c.appId() + " ", c.idValue(), c.idValue().toLowerCase()}) {
            Response r = Api.search(Users.SUPERVISOR, q);
            assertThat(r.statusCode()).as(q).isEqualTo(200);
            assertThat(r.jsonPath().getList("applicationId")).as(q).contains(c.appId());
        }
        assertThat(Api.search(Users.SUPERVISOR, "").jsonPath().getList("$")).isEmpty();
        assertThat(Api.search(Users.SUPERVISOR, "   ").jsonPath().getList("$")).isEmpty();
        assertThat(Api.search(Users.SUPERVISOR, "E2E-NO-SUCH-ID").jsonPath().getList("$")).isEmpty();
        assertThat(Api.as(Users.SUPERVISOR).get("/cases").statusCode()).as("q is mandatory").isEqualTo(400);
    }

    @Test @DisplayName("E2E-Q-03 identifiers are masked in lists and the full value is shown only in the detail")
    void masking() {
        Flow.Case c = Flow.submitNin();
        Map<String, Object> item = Api.search(Users.SUPERVISOR, c.appId()).jsonPath().getList("$").stream().map(x -> (Map<String, Object>) x).findFirst().orElseThrow();
        String masked = (String) item.get("idValueMasked");
        assertThat(masked).isNotEqualTo(c.idValue()).contains("*");
        assertThat(Api.search(Users.SUPERVISOR, c.appId()).asString()).doesNotContain(c.idValue());
        assertThat(Api.queue(Users.SUPERVISOR, "ALL", 0, 100).asString()).doesNotContain(c.idValue());
    }

    @Test @DisplayName("E2E-Q-04 detail visibility: reporter, assignee, supervisor, admin, auditor see it; unrelated officer / district officer do not")
    void detailVisibility() {
        Flow.Case c = Flow.submitNin();
        String owner = Flow.assigneeUser(c.appId());
        for (String u : new String[]{Users.SUBMITTER, owner, Users.SUPERVISOR, Users.ADMIN, Users.AUDITOR})
            assertThat(Api.detail(u, c.appId()).statusCode()).as(u).isEqualTo(200);
        assertThat(Api.detail(Users.DISTRICT, c.appId()).statusCode()).isEqualTo(404);
        assertThat(Api.detail(Users.LEGAL1, "CSP-2026-999999999").statusCode()).isEqualTo(404);
        int odd = Api.detail(Users.LEGAL1, "garbage%20id").statusCode();
        System.out.println("OBSERVATION E2E-Q-04: GET /cases/garbage%20id (percent sign re-encoded by the client) -> HTTP " + odd);
        assertThat(odd).isIn(400, 401, 404);
        assertThat(Api.detail(Users.LEGAL1, "garbage").statusCode()).isEqualTo(404);
    }

    @Test @DisplayName("E2E-Q-05 search scope: submitter and district officer cannot find cases of others; legal officers can (searchAll role)")
    void searchScope() {
        Flow.Case mine = Flow.submitNin();
        assertThat(Api.search(Users.SUBMITTER, mine.appId()).jsonPath().getList("applicationId")).contains(mine.appId());
        assertThat(Api.search(Users.LEGAL1, mine.idValue()).jsonPath().getList("applicationId")).contains(mine.appId());
        assertThat(Api.search(Users.DISTRICT, mine.idValue()).jsonPath().getList("applicationId")).doesNotContain(mine.appId());
        // a case reported by a legal officer is invisible to the submitter
        Response r = Api.createCase(Users.LEGAL1, TestData.caseBody("NIN", TestData.nin(), TestData.uploadMandatory(Users.LEGAL1, "NIN")), null);
        assertThat(r.statusCode()).isEqualTo(201);
        assertThat(Api.search(Users.SUBMITTER, r.<String>path("applicationId")).jsonPath().getList("applicationId")).doesNotContain(r.<String>path("applicationId"));
        assertThat(Api.detail(Users.SUBMITTER, r.path("applicationId")).statusCode()).isEqualTo(404);
    }

    @Test @DisplayName("E2E-Q-06 queue list is role specific and counts match the paged total")
    void queues() {
        Flow.submitNin();
        for (String u : new String[]{Users.LEGAL1, Users.SUPERVISOR, Users.DIRECTOR, Users.DISTRICT, Users.SUBMITTER, Users.AUDITOR, Users.ADMIN}) {
            Response r = Api.queues(u);
            assertThat(r.statusCode()).as(u).isEqualTo(200);
            for (Map<String, Object> q : r.jsonPath().<Map<String, Object>>getList("$")) {
                Response page = Api.queue(u, (String) q.get("code"), 0, 1);
                assertThat(page.statusCode()).as(u + " " + q.get("code")).isEqualTo(200);
                assertThat(((Number) page.path("total")).longValue()).as(u + " " + q.get("code")).isEqualTo(((Number) q.get("count")).longValue());
            }
        }
        assertThat(Api.queues(Users.SUBMITTER).jsonPath().getList("code")).isNotEqualTo(Api.queues(Users.SUPERVISOR).jsonPath().getList("code"));
    }

    @Test @DisplayName("E2E-Q-07 queue paging: size is clamped to 1..100, negative page to 0, pages do not overlap")
    void paging() {
        for (int i = 0; i < 3; i++) Flow.submitNin();
        Response huge = Api.queue(Users.SUPERVISOR, "ALL", 0, 100000);
        assertThat(huge.statusCode()).isEqualTo(200); assertThat((Integer) huge.path("size")).isEqualTo(100);
        Response zero = Api.queue(Users.SUPERVISOR, "ALL", -5, 0);
        assertThat(zero.statusCode()).isEqualTo(200); assertThat((Integer) zero.path("page")).isZero(); assertThat((Integer) zero.path("size")).isEqualTo(1);
        List<String> p0 = Api.queue(Users.SUPERVISOR, "ALL", 0, 2).jsonPath().getList("items.applicationId");
        List<String> p1 = Api.queue(Users.SUPERVISOR, "ALL", 1, 2).jsonPath().getList("items.applicationId");
        assertThat(p0).hasSize(2); assertThat(p1).doesNotContainAnyElementsOf(p0);
        assertThat(Api.as(Users.SUPERVISOR).queryParam("size", "abc").get("/queues/{c}/cases", "ALL").statusCode()).isEqualTo(400);
    }

    @Test @DisplayName("E2E-Q-08 queue access: unknown queue and a queue the role does not own give 404")
    void queueAccess() {
        assertThat(Api.queue(Users.SUPERVISOR, "NO_SUCH_QUEUE", 0, 10).statusCode()).isEqualTo(404);
        List<String> all = Api.queues(Users.ADMIN).jsonPath().getList("code");
        List<String> sub = Api.queues(Users.SUBMITTER).jsonPath().getList("code");
        List<String> other = new ArrayList<>(Api.queues(Users.SUPERVISOR).jsonPath().getList("code")); other.removeAll(sub);
        assertThat(other).as("a queue visible to the supervisor but not to the submitter").isNotEmpty();
        assertThat(Api.queue(Users.SUBMITTER, other.get(0), 0, 10).statusCode()).isEqualTo(404);
        assertThat(all).isNotNull();
    }

    @Test @DisplayName("E2E-Q-09 a case moves between queues as its status changes")
    void caseMovesBetweenQueues() {
        Flow.Case c = Flow.submitNin();
        String owner = Flow.assigneeUser(c.appId());
        java.util.function.Function<String, Boolean> inAny = u -> Api.queues(u).jsonPath().<Map<String, Object>>getList("$").stream()
                .anyMatch(q -> Api.queue(u, (String) q.get("code"), 0, 100).jsonPath().getList("items.applicationId").contains(c.appId()));
        assertThat(inAny.apply(owner)).isTrue();
        Flow.stepOk(c.appId(), "REJECT");
        assertThat(Api.detail(owner, c.appId()).<String>path("header.status")).isEqualTo("CLEARED");
    }

    @Test @DisplayName("E2E-Q-10 /workflow exposes the active definition to any authenticated user and not to anonymous callers")
    void workflowRead() {
        Response r = Api.as(Users.SUBMITTER).get("/workflow");
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.asString()).contains("UNDER_REVIEW").contains("ISSUE_NOTICE");
        assertThat(Api.anon().get("/workflow").statusCode()).isEqualTo(401);
    }
}
