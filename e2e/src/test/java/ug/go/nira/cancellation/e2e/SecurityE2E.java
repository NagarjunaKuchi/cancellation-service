package ug.go.nira.cancellation.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;

import io.restassured.RestAssured;
import io.restassured.response.Response;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ug.go.nira.cancellation.e2e.support.*;

@Tag("security")
class SecurityE2E extends BaseE2E {

    private static io.restassured.specification.RequestSpecification direct() { return RestAssured.given().baseUri(Config.SERVICE_URL); }

    @Test @DisplayName("E2E-SEC-01 health endpoint is public and shows no component details")
    void healthPublic() {
        direct().get("/actuator/health").then().statusCode(200).body("status", equalTo("UP")).body("components", nullValue());
        direct().get("/actuator/health/readiness").then().statusCode(200).body("status", equalTo("UP"));
        direct().get("/actuator/health/liveness").then().statusCode(200).body("status", equalTo("UP"));
    }

    @Test @DisplayName("E2E-SEC-02 prometheus needs the admin role: 401 anonymous, 403 submitter, 200 admin")
    void prometheusProtected() {
        direct().get("/actuator/prometheus").then().statusCode(401);
        direct().auth().oauth2(Users.token(Users.SUBMITTER)).get("/actuator/prometheus").then().statusCode(403);
        direct().auth().oauth2(Users.token(Users.ADMIN)).get("/actuator/prometheus").then().statusCode(200)
                .body(containsString("cancellation_outbox_pending")).body(containsString("jvm_memory_used_bytes"));
    }

    @ParameterizedTest(name = "E2E-SEC-03 {0} is not exposed even to an administrator")
    @ValueSource(strings = {"env", "heapdump", "beans", "configprops", "mappings", "loggers", "threaddump"})
    void dangerousActuatorEndpointsNotExposed(String ep) {
        int anon = direct().get("/actuator/" + ep).statusCode();
        int admin = direct().auth().oauth2(Users.token(Users.ADMIN)).get("/actuator/" + ep).statusCode();
        assertThat(anon).isIn(401, 403, 404);
        assertThat(admin).as("admin gets " + ep).isIn(404);
    }

    @ParameterizedTest(name = "E2E-SEC-04 GET {0} without a token is 401")
    @ValueSource(strings = {"/me", "/cases?q=x", "/cases/CSP-2026-000000001", "/queues", "/queues/REVIEW/cases", "/workflow",
            "/admin/workflow/versions", "/ref-data/UNIT", "/reports/guest-token?dashboard=x", "/documents/00000000-0000-0000-0000-000000000000/content"})
    void getWithoutTokenIs401(String path) { Api.anon().get(path).then().statusCode(401); }

    @ParameterizedTest(name = "E2E-SEC-05 POST/PUT {0} without a token is 401")
    @ValueSource(strings = {"/cases", "/cases/X/actions", "/documents", "/admin/workflow/validate", "/admin/workflow/drafts", "/admin/workflow/1/publish", "/admin/workflow/1/copy-to-draft"})
    void writeWithoutTokenIs401(String path) { Api.anon().contentType("application/json").body("{}").post(path).then().statusCode(401); }

    @Test @DisplayName("E2E-SEC-06 malformed, tampered and unsigned tokens are rejected with 401")
    void badTokens() {
        Api.withToken("not-a-jwt").get("/me").then().statusCode(401);
        String good = Users.token(Users.LEGAL1);
        String tampered = good.substring(0, good.length() - 4) + (good.endsWith("AAAA") ? "BBBB" : "AAAA");
        Api.withToken(tampered).get("/me").then().statusCode(401);
        // payload swap: keep header+signature, change payload to claim admin
        String[] p = good.split("\\.");
        String evil = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"sub\":\"x\",\"realm_access\":{\"roles\":[\"CAN_ADMIN\"]}}".getBytes());
        Api.withToken(p[0] + "." + evil + "." + p[2]).get("/admin/workflow/versions").then().statusCode(401);
        String none = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes())
                + "." + evil + ".";
        Api.withToken(none).get("/admin/workflow/versions").then().statusCode(401);
        // an already-expired unsigned token
        String exp = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"sub\":\"x\",\"exp\":1}".getBytes());
        Api.withToken(none.split("\\.")[0] + "." + exp + ".").get("/me").then().statusCode(401);
    }

    @Test @DisplayName("E2E-SEC-07 API responses carry the security headers and a correlation id")
    void headers() {
        Response r = direct().auth().oauth2(Users.token(Users.LEGAL1)).header("X-Correlation-Id", "e2e-corr-123").get("/api/v1/me");
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.header("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(r.header("X-Frame-Options")).isEqualTo("DENY");
        assertThat(r.header("Referrer-Policy")).isEqualTo("no-referrer");
        assertThat(r.header("X-Correlation-Id")).isEqualTo("e2e-corr-123");
        Response g = direct().auth().oauth2(Users.token(Users.LEGAL1)).get("/api/v1/me");
        assertThat(g.header("X-Correlation-Id")).as("generated when absent").isNotBlank();
        assertThat(g.header("Server")).as("server banner").isNull();
    }

    @Test @DisplayName("E2E-SEC-08 CORS allows the configured origin only")
    void cors() {
        Response ok = direct().header("Origin", "http://localhost:4200").header("Access-Control-Request-Method", "GET")
                .header("Access-Control-Request-Headers", "authorization").options("/api/v1/me");
        assertThat(ok.header("Access-Control-Allow-Origin")).isEqualTo("http://localhost:4200");
        Response bad = direct().header("Origin", "http://evil.example").header("Access-Control-Request-Method", "GET")
                .header("Access-Control-Request-Headers", "authorization").options("/api/v1/me");
        assertThat(bad.header("Access-Control-Allow-Origin")).isNull();
        assertThat(bad.statusCode()).isIn(401, 403);
    }

    @Test @DisplayName("E2E-SEC-09 role checks: non-admin roles cannot use admin APIs, wrong roles cannot submit or act")
    void privilegeEscalation() {
        for (String u : new String[]{Users.SUBMITTER, Users.LEGAL1, Users.SUPERVISOR, Users.DISTRICT, Users.DIRECTOR, Users.AUDITOR}) {
            Api.as(u).get("/admin/workflow/versions").then().statusCode(403);
            Api.as(u).contentType("application/json").body("{}").post("/admin/workflow/validate").then().statusCode(403);
            Api.as(u).contentType("application/json").body("{\"label\":\"x\"}").put("/admin/ref-data/E2E_TYPE/X").then().statusCode(403);
        }
        Response r = create(Users.DIRECTOR, TestData.caseBody("NIN", TestData.nin(), java.util.List.of()));
        assertThat(r.statusCode()).as("executive director cannot submit").isEqualTo(403);
        Response a = create(Users.AUDITOR, TestData.caseBody("NIN", TestData.nin(), java.util.List.of()));
        assertThat(a.statusCode()).as("auditor cannot submit").isEqualTo(403);
    }

    @Test @DisplayName("E2E-SEC-10 a user who is not assignee, owner, reporter and has no search-all role gets 404")
    void resourceLevelAccess() {
        Flow.Case c = Flow.submitNin();
        Api.detail(Users.DISTRICT, c.appId()).then().statusCode(404);
        Api.search(Users.DISTRICT, c.appId()).then().statusCode(200).body("size()", is(0));
        Api.detail(Users.SUBMITTER, c.appId()).then().statusCode(200);   // reporter
        Api.detail(Users.AUDITOR, c.appId()).then().statusCode(200);     // search-all role
        Api.act(Users.DISTRICT, c.appId(), "ISSUE_NOTICE", null, Map.of(), null, null).then().statusCode(404);
    }

    @Test @DisplayName("E2E-SEC-11 SQL-injection strings are treated as data (search and create)")
    void sqlInjection() {
        for (String q : new String[]{"' OR '1'='1", "x'; DROP TABLE cs_case;--", "%", "_", "\" OR 1=1 --"})
            Api.search(Users.LEGAL1, q).then().statusCode(200).body("size()", is(0));
        String evil = TestData.nin() + "'; DROP TABLE cs_case;--";
        Map<String, Object> b = TestData.caseBody("NIN", evil, TestData.uploadMandatory(Users.SUBMITTER, "NIN"));
        Response r = create(Users.SUBMITTER, b);
        assertThat(r.statusCode()).isEqualTo(201);
        assertThat(Db.caseRow(r.path("applicationId")).get("id_value")).isEqualTo(evil.toUpperCase());
        assertThat(Db.count("select count(*) from cs_case")).isGreaterThan(0);
        // second-order: searching for the stored value finds exactly that case
        Api.search(Users.LEGAL1, evil).then().statusCode(200).body("size()", is(1));
    }

    @Test @DisplayName("E2E-SEC-12 stored script content is returned as inert JSON data (no sanitising, JSON content type, nosniff)")
    void xssPayload() {
        String xss = "<script>alert('x')</script><img src=x onerror=alert(1)>";
        Map<String, Object> b = TestData.caseBody("NIN", TestData.nin(), TestData.uploadMandatory(Users.SUBMITTER, "NIN"));
        b.put("reasonCode", "OTHER"); b.put("reasonComment", xss);
        Response r = create(Users.SUBMITTER, b);
        assertThat(r.statusCode()).as(r.asString()).isEqualTo(201);
        Response d = Api.detail(Users.LEGAL1, r.path("applicationId"));
        assertThat(d.contentType()).startsWith("application/json");
        assertThat(d.header("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat((String) d.path("header.reasonComment")).isEqualTo(xss);   // stored verbatim; the UI must escape on output
    }

    @Test @DisplayName("E2E-SEC-13 mass assignment: server-controlled fields in the create body are ignored")
    void massAssignment() {
        Map<String, Object> b = TestData.caseBody("NIN", TestData.nin(), TestData.uploadMandatory(Users.SUBMITTER, "NIN"));
        b.put("status", "CLEARED"); b.put("applicationId", "HACK-0001"); b.put("assignedToId", Users.id(Users.SUBMITTER));
        b.put("reporterId", "someone-else"); b.put("closedAt", "2020-01-01T00:00:00Z"); b.put("workflowVersion", 99); b.put("version", 50);
        Response r = create(Users.SUBMITTER, b);
        assertThat(r.statusCode()).isEqualTo(201);
        Map<String, Object> row = Db.caseRow(r.path("applicationId"));
        assertThat(row.get("status")).isEqualTo("UNDER_REVIEW");
        assertThat((String) row.get("application_id")).startsWith("CSP-");
        assertThat(row.get("reporter_id")).isEqualTo(Users.id(Users.SUBMITTER));
        assertThat(row.get("assigned_to_id")).isNotEqualTo(Users.id(Users.SUBMITTER));
        assertThat(row.get("closed_at")).isNull();
        assertThat(((Number) row.get("workflow_version")).intValue()).isLessThan(99);
    }

    @Test @DisplayName("E2E-SEC-14 path traversal: file names are sanitised and ids are not used as paths")
    void pathTraversal() {
        Response u = Api.upload(Users.SUBMITTER, "SUBMISSION|SUPPORTING_EVIDENCE", "e2e-../../../etc/passwd.pdf", TestData.pdf(), "application/pdf");
        assertThat(u.statusCode()).as(u.asString()).isEqualTo(200);
        String id = u.path("id");
        Map<String, Object> row = Db.one("select file_name, object_key from cs_document where id = ?::uuid", id);
        assertThat((String) row.get("file_name")).doesNotContain("/").doesNotContain("\\");
        assertThat((String) row.get("object_key")).matches("staged/[0-9a-f-]{36}");   // staged under a random id until the case exists; never built from the file name
        Api.as(Users.SUBMITTER).get("/documents/{id}/content", "../../etc/passwd").then().statusCode(anyOf(is(400), is(404)));
        Api.as(Users.SUBMITTER).urlEncodingEnabled(false).get("/documents/%2e%2e%2f%2e%2e%2fetc%2fpasswd/content").then().statusCode(anyOf(is(400), is(404)));
    }

    @Test @DisplayName("E2E-SEC-15 error responses leak no stack traces or class names")
    void noInternalsInErrors() {
        String[] bodies = {
                Api.as(Users.LEGAL1).contentType("application/json").body("{bad json").post("/cases").asString(),
                Api.as(Users.LEGAL1).get("/queues/REVIEW/cases?page=abc").asString(),
                Api.as(Users.LEGAL1).get("/no/such/path").asString(),
                Api.as(Users.LEGAL1).delete("/cases").asString(),
                Api.as(Users.LEGAL1).get("/documents/not-a-uuid/content").asString()};
        for (String b : bodies) assertThat(b).doesNotContain("Exception").doesNotContain("at ug.go.nira").doesNotContain("org.springframework").doesNotContain("\tat ");
    }

    @Test @DisplayName("E2E-SEC-16 search results mask the identifier, detail returns it in full only to permitted users")
    void piiMasking() {
        Flow.Case c = Flow.submitNin();
        Response s = Api.search(Users.LEGAL1, c.appId());
        assertThat(s.asString()).doesNotContain(c.idValue());
        assertThat((String) s.path("[0].idValueMasked")).endsWith(c.idValue().substring(c.idValue().length() - 4)).contains("*");
        assertThat((String) Api.detail(Users.LEGAL1, c.appId()).path("header.idValue")).isEqualTo(c.idValue());
    }

    @Test @DisplayName("E2E-SEC-17 reference data and workflow responses contain no secrets")
    void noSecretsInConfigEndpoints() {
        String all = Api.as(Users.SUBMITTER).get("/ref-data/SETTING").asString() + Api.as(Users.SUBMITTER).get("/workflow").asString();
        assertThat(all.toLowerCase()).doesNotContain("password").doesNotContain("secret").doesNotContain("private key");
    }

    @Test @DisplayName("E2E-SEC-18 a 13 MB upload is refused before it reaches the application (no 5xx)")
    void oversizeBody() {
        byte[] big = new byte[13 * 1024 * 1024]; big[0] = '%'; big[1] = 'P'; big[2] = 'D'; big[3] = 'F';
        Response r = Api.upload(Users.SUBMITTER, "SUBMISSION|SUPPORTING_EVIDENCE", "e2e-big.pdf", big, "application/pdf");
        assertThat(r.statusCode()).isBetween(400, 499);
    }
}
