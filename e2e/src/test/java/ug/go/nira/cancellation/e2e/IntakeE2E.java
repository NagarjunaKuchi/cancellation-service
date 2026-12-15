package ug.go.nira.cancellation.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;

import io.restassured.response.Response;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ug.go.nira.cancellation.e2e.support.*;

/** POST /cases : intake workflow, validation, idempotency, duplicate and concurrency behaviour, with persisted-state checks. */
@Tag("functional")
class IntakeE2E extends BaseE2E {

    private static Map<String, Object> body() { return TestData.validNinBody(Users.SUBMITTER); }

    @Test @DisplayName("E2E-INT-01 submit NIN: 201, persisted case, events, documents, outbox")
    void happyPathNin() {
        Map<String, Object> b = body();
        Response r = create(Users.SUBMITTER, b);
        assertThat(r.statusCode()).as(r.asString()).isEqualTo(201);
        String app = r.path("applicationId");
        assertThat(app).matches("CSP-\\d{4}-\\d{9}");
        assertThat((String) r.path("status")).isEqualTo("UNDER_REVIEW");
        Map<String, Object> row = Db.caseRow(app);
        assertThat(row.get("id_type")).isEqualTo("NIN");
        assertThat(row.get("id_value")).isEqualTo(b.get("idValue"));
        assertThat(row.get("reporter_id")).isEqualTo(Users.id(Users.SUBMITTER));
        assertThat(row.get("assigned_to_id")).isIn(Users.id(Users.LEGAL1), Users.id(Users.LEGAL2));
        assertThat(row.get("closed_at")).isNull();
        assertThat(row.get("contact_email")).isEqualTo("applicant@example.org");
        assertThat(row.get("attrs").toString()).contains("tncVersion");
        assertThat(((Number) row.get("version")).longValue()).isEqualTo(((Number) r.path("version")).longValue());
        List<Map<String, Object>> ev = Db.events(app);
        assertThat(ev).extracting(e -> e.get("action")).containsExactly("SUBMIT", "REVIEW");
        assertThat(ev.get(0).get("correlation_id")).isNotNull();
        assertThat(ev.get(1).get("to_status")).isEqualTo("UNDER_REVIEW");
        List<Map<String, Object>> docs = Db.documents(app);
        assertThat(docs).hasSize(2).allSatisfy(d -> { assertThat(d.get("state")).isEqualTo("ATTACHED"); assertThat(d.get("checksum_sha256").toString().trim()).hasSize(64); });
        await(Duration.ofSeconds(40), () -> Db.outbox(app).stream().allMatch(o -> "SENT".equals(o.get("state"))) && Db.outbox(app).size() >= 3);
        assertThat(Db.outbox(app)).extracting(o -> o.get("payload").toString())
                .anySatisfy(p -> assertThat(p).contains("SET_STOPLISTED")).anySatisfy(p -> assertThat(p).contains("SEND_STATUS_MA"))
                .anySatisfy(p -> assertThat(p).contains("STOP_LIST_SUBMITTED"));
        assertThat((String) Api.detail(Users.LEGAL1, app).path("header.createdAt")).endsWith("Z");
    }

    @Test @DisplayName("E2E-INT-02 submit AIN works the same way")
    void happyPathAin() {
        Map<String, Object> b = TestData.caseBody("AIN", TestData.ain(), TestData.uploadMandatory(Users.SUBMITTER, "AIN"));
        Response r = create(Users.SUBMITTER, b);
        assertThat(r.statusCode()).as(r.asString()).isEqualTo(201);
        assertThat(Db.caseRow(r.path("applicationId")).get("id_type")).isEqualTo("AIN");
    }

    @Test @DisplayName("E2E-INT-03 a legal officer may also submit and is never assigned their own case")
    void officerSubmits() {
        for (int i = 0; i < 3; i++) {
            Response r = create(Users.LEGAL1, TestData.caseBody("NIN", TestData.nin(), TestData.uploadMandatory(Users.LEGAL1, "NIN")));
            assertThat(r.statusCode()).as(r.asString()).isEqualTo(201);
            Map<String, Object> row = Db.caseRow(r.path("applicationId"));
            assertThat(row.get("reporter_id")).isEqualTo(Users.id(Users.LEGAL1));
            assertThat(row.get("assigned_to_id")).isEqualTo(Users.id(Users.LEGAL2));
        }
    }

    @Test @DisplayName("E2E-INT-04 round-robin assignment alternates between the two legal officers")
    void roundRobin() {
        List<String> assignees = new ArrayList<>();
        for (int i = 0; i < 4; i++) assignees.add(Flow.assigneeUser(Flow.submitNin().appId()));
        assertThat(assignees).containsOnly(Users.LEGAL1, Users.LEGAL2);
        assertThat(Collections.frequency(assignees, Users.LEGAL1)).isEqualTo(2);
        for (int i = 0; i < 3; i++) assertThat(assignees.get(i)).isNotEqualTo(assignees.get(i + 1));
    }

    @ParameterizedTest(name = "E2E-INT-05 missing/blank {0} gives 422 VALIDATION naming the field")
    @ValueSource(strings = {"idType", "idValue", "reasonCode", "requestingEntity"})
    void missingMandatory(String field) {
        for (Object bad : new Object[]{null, "", "   "}) {
            Map<String, Object> b = body();
            if (bad == null) b.remove(field); else b.put(field, bad);
            Response r = create(Users.SUBMITTER, b);
            assertThat(r.statusCode()).as(field + "=" + bad + " " + r.asString()).isEqualTo(422);
            assertThat((String) r.path("code")).isEqualTo("VALIDATION");
            assertThat(r.path("details").toString()).contains(field);
            assertThat(Db.count("select count(*) from cs_case where id_value = ?", String.valueOf(b.get("idValue")).trim().toUpperCase())).isZero();
        }
    }

    @Test @DisplayName("E2E-INT-06 terms not accepted, missing or false gives 422")
    void termsMustBeAccepted() {
        Map<String, Object> b = body(); b.put("termsAccepted", false);
        assertThat(create(Users.SUBMITTER, b).statusCode()).isEqualTo(422);
        b.remove("termsAccepted");
        assertThat(create(Users.SUBMITTER, b).statusCode()).isEqualTo(422);
    }

    @Test @DisplayName("E2E-INT-07 unsupported values: idType, reason, entity, OTHER without text")
    void unsupportedValues() {
        Map<String, Object> b = body(); b.put("idType", "PASSPORT");
        assertThat(create(Users.SUBMITTER, b).statusCode()).isEqualTo(422);
        b = body(); b.put("reasonCode", "NO_SUCH_REASON");
        assertThat(create(Users.SUBMITTER, b).statusCode()).isEqualTo(422);
        b = body(); b.put("requestingEntity", "NO_SUCH_ENTITY");
        assertThat(create(Users.SUBMITTER, b).statusCode()).isEqualTo(422);
        b = body(); b.put("reasonCode", "OTHER");
        Response r = create(Users.SUBMITTER, b);
        assertThat(r.statusCode()).isEqualTo(422); assertThat(r.path("details").toString()).contains("reasonComment");
        b = body(); b.put("requestingEntity", "OTHER");
        r = create(Users.SUBMITTER, b);
        assertThat(r.statusCode()).isEqualTo(422); assertThat(r.path("details").toString()).contains("requestingEntityOther");
    }

    @Test @DisplayName("E2E-INT-08 length boundaries: idValue 50/51, email 254/255, phone 30/31, country 10/11")
    void lengthBoundaries() {
        Map<String, Object> b = body(); b.put("idValue", TestData.idOfLength(50));
        assertThat(create(Users.SUBMITTER, b).statusCode()).as("idValue 50").isEqualTo(201);
        b = body(); b.put("idValue", TestData.idOfLength(51));
        assertThat(create(Users.SUBMITTER, b).statusCode()).as("idValue 51").isEqualTo(422);
        b = body(); b.put("contactEmail", "a".repeat(242) + "@example.org");
        assertThat(create(Users.SUBMITTER, b).statusCode()).as("email 254").isEqualTo(201);
        b = body(); b.put("contactEmail", "a".repeat(243) + "@example.org");
        assertThat(create(Users.SUBMITTER, b).statusCode()).as("email 255").isEqualTo(422);
        b = body(); b.put("contactPhone", "7".repeat(30));
        assertThat(create(Users.SUBMITTER, b).statusCode()).as("phone 30").isEqualTo(201);
        b = body(); b.put("contactPhone", "7".repeat(31));
        assertThat(create(Users.SUBMITTER, b).statusCode()).as("phone 31").isEqualTo(422);
        b = body(); b.put("contactCountryCode", "+".repeat(11));
        assertThat(create(Users.SUBMITTER, b).statusCode()).as("country 11").isEqualTo(422);
    }

    @Test @DisplayName("E2E-INT-09 malformed bodies: empty, array, wrong types, wrong content type")
    void malformedBodies() {
        assertThat(Api.as(Users.SUBMITTER).contentType("application/json").body("").post("/cases").statusCode()).isEqualTo(400);
        assertThat(Api.as(Users.SUBMITTER).contentType("application/json").body("[]").post("/cases").statusCode()).isEqualTo(400);
        assertThat(Api.as(Users.SUBMITTER).contentType("application/json").body("{}").post("/cases").statusCode()).isEqualTo(422);
        Map<String, Object> b = body(); b.put("termsAccepted", "maybe");
        assertThat(create(Users.SUBMITTER, b).statusCode()).isEqualTo(400);
        b = body(); b.put("documentIds", "abc");
        assertThat(create(Users.SUBMITTER, b).statusCode()).isEqualTo(400);
        b = body(); b.put("documentIds", List.of("not-a-uuid"));
        assertThat(create(Users.SUBMITTER, b).statusCode()).isEqualTo(400);
        Response r = Api.as(Users.SUBMITTER).contentType("text/plain").body("hello").post("/cases");
        assertThat(r.statusCode()).isEqualTo(415);
        assertThat((String) r.path("code")).isEqualTo("REQUEST_REJECTED");
    }

    @Test @DisplayName("E2E-INT-10 unicode and special characters are stored verbatim")
    void unicode() {
        String text = "Ñandi 🙂 日本語 العربية \"quotes\" 'single' <b>&amp;</b> \\ backslash\nnew line";
        Map<String, Object> b = body(); b.put("reasonCode", "OTHER"); b.put("reasonComment", text);
        b.put("requestingEntity", "OTHER"); b.put("requestingEntityOther", "Агентство 机构");
        Response r = create(Users.SUBMITTER, b);
        assertThat(r.statusCode()).as(r.asString()).isEqualTo(201);
        Map<String, Object> row = Db.caseRow(r.path("applicationId"));
        assertThat(row.get("reason_comment")).isEqualTo(text);
        assertThat(row.get("requesting_entity_other")).isEqualTo("Агентство 机构");
        assertThat((String) Api.detail(Users.LEGAL1, r.path("applicationId")).path("header.reasonComment")).isEqualTo(text);
    }

    @Test @DisplayName("E2E-INT-11 identifiers are trimmed and upper-cased, and the duplicate check uses the normalised value")
    void normalisation() {
        String nin = TestData.nin();
        Map<String, Object> b = TestData.caseBody("nin", "  " + nin.toLowerCase() + "  ", docs(Users.SUBMITTER));
        Response r = create(Users.SUBMITTER, b);
        assertThat(r.statusCode()).as(r.asString()).isEqualTo(201);
        Map<String, Object> row = Db.caseRow(r.path("applicationId"));
        assertThat(row.get("id_type")).isEqualTo("NIN"); assertThat(row.get("id_value")).isEqualTo(nin);
        Response dup = create(Users.SUBMITTER, TestData.caseBody("NIN", nin, docs(Users.SUBMITTER)));
        assertThat(dup.statusCode()).isEqualTo(409);
        assertThat((String) dup.path("code")).isEqualTo("ALREADY_OPEN");
    }

    @Test @DisplayName("E2E-INT-12 second open case for the same NIN: 409 ALREADY_OPEN, nothing persisted, documents stay reusable")
    void duplicateOpenCase() {
        Map<String, Object> first = body();
        assertThat(create(Users.SUBMITTER, first).statusCode()).isEqualTo(201);
        List<String> docs2 = docs(Users.SUBMITTER);
        Map<String, Object> second = TestData.caseBody("NIN", (String) first.get("idValue"), docs2);
        Response r = create(Users.SUBMITTER, second);
        assertThat(r.statusCode()).isEqualTo(409);
        assertThat((String) r.path("code")).isEqualTo("ALREADY_OPEN");
        assertThat(Db.count("select count(*) from cs_case where id_value = ?", first.get("idValue"))).isEqualTo(1);
        // transaction rolled back: the second set of documents is still STAGED and unattached
        for (String d : docs2) { Map<String, Object> row = Db.one("select state, case_id from cs_document where id = ?::uuid", d); assertThat(row.get("state")).isEqualTo("STAGED"); assertThat(row.get("case_id")).isNull(); }
        // and the failed attempt produced no outbox/event rows beyond the first case's own
        assertThat(Db.count("select count(*) from cs_case_event e join cs_case c on c.id=e.case_id where c.id_value = ?", first.get("idValue"))).isEqualTo(2);
    }

    @Test @DisplayName("E2E-INT-13 mandatory documents: none, only one of two, unknown ids, already-used ids")
    void documentRules() {
        String nin = TestData.nin();
        Response none = create(Users.SUBMITTER, TestData.caseBody("NIN", nin, List.of()));
        assertThat(none.statusCode()).isEqualTo(422); assertThat((String) none.path("code")).isEqualTo("DOCUMENTS_REQUIRED");
        assertThat(none.path("details").toString()).contains("SUBMISSION");
        List<String> mandatory = TestData.mandatoryDocs("SUBMISSION", "NIN");
        Response one = create(Users.SUBMITTER, TestData.caseBody("NIN", nin, List.of(Api.uploadOk(Users.SUBMITTER, mandatory.get(0)))));
        assertThat(one.statusCode()).isEqualTo(422); assertThat((String) one.path("code")).isEqualTo("DOCUMENTS_REQUIRED");
        assertThat(Db.count("select count(*) from cs_case where id_value = ?", nin)).isZero();
        // documents unknown to the system
        List<String> fake = List.of(UUID.randomUUID().toString(), UUID.randomUUID().toString());
        Response unk = create(Users.SUBMITTER, TestData.caseBody("NIN", nin, fake));
        assertThat(unk.statusCode()).isEqualTo(422);
        // a document already attached to a case cannot be used again
        Map<String, Object> a = body();
        assertThat(create(Users.SUBMITTER, a).statusCode()).isEqualTo(201);
        @SuppressWarnings("unchecked") List<String> used = (List<String>) a.get("documentIds");
        Response reuse = create(Users.SUBMITTER, TestData.caseBody("NIN", nin, used));
        assertThat(reuse.statusCode()).isEqualTo(422);
        assertThat((String) reuse.path("code")).as("all documents already used -> the mandatory check fails first").isIn("DOCUMENTS_REQUIRED", "DOCUMENT_NOT_AVAILABLE");
        // fresh mandatory documents plus one already-attached extra document: rejected, and the fresh ones stay STAGED
        List<String> fresh = docs(Users.SUBMITTER);
        List<String> mixed = new ArrayList<>(fresh); mixed.add(used.get(0));
        Response m = create(Users.SUBMITTER, TestData.caseBody("NIN", nin, mixed));
        assertThat(m.statusCode()).isEqualTo(422); assertThat((String) m.path("code")).isEqualTo("DOCUMENT_NOT_AVAILABLE");
        assertThat(Db.count("select count(*) from cs_case where id_value = ?", nin)).isZero();
        for (String d : fresh) assertThat(Db.one("select state from cs_document where id = ?::uuid", d).get("state")).isEqualTo("STAGED");
    }

    @Test @DisplayName("E2E-INT-14 idempotency: replay returns the original outcome without a second case; foreign or malformed key rejected")
    void idempotency() {
        String key = "e2e-" + UUID.randomUUID();
        Map<String, Object> b = body();
        Response r1 = Api.createCase(Users.SUBMITTER, b, key);
        assertThat(r1.statusCode()).isEqualTo(201);
        Response r2 = Api.createCase(Users.SUBMITTER, b, key);
        assertThat(r2.statusCode()).isEqualTo(201);
        assertThat((String) r2.path("applicationId")).isEqualTo(r1.path("applicationId"));
        assertThat(Db.count("select count(*) from cs_case where idempotency_key = ?", key)).isEqualTo(1);
        // the replay does not look at the new body
        Response r3 = Api.createCase(Users.SUBMITTER, body(), key);
        assertThat((String) r3.path("applicationId")).isEqualTo(r1.path("applicationId"));
        Response foreign = Api.createCase(Users.LEGAL1, body2(Users.LEGAL1), key);
        assertThat(foreign.statusCode()).isEqualTo(409); assertThat((String) foreign.path("code")).isEqualTo("IDEMPOTENCY_KEY_USED");
        Response shortKey = Api.createCase(Users.SUBMITTER, body(), "abc");
        assertThat(shortKey.statusCode()).isEqualTo(422);
        Response badChars = Api.createCase(Users.SUBMITTER, body(), "has space and !!! chars");
        assertThat(badChars.statusCode()).isEqualTo(422);
    }

    private static Map<String, Object> body2(String user) { return TestData.caseBody("NIN", TestData.nin(), TestData.uploadMandatory(user, "NIN")); }

    @Test @DisplayName("E2E-INT-15 concurrency: 8 simultaneous submissions for one NIN create exactly one case")
    void concurrentDuplicates() {
        String nin = TestData.nin();
        List<Map<String, Object>> bodies = new ArrayList<>();
        for (int i = 0; i < 8; i++) bodies.add(TestData.caseBody("NIN", nin, docs(Users.SUBMITTER)));
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (Map<String, Object> b : bodies) tasks.add(() -> create(Users.SUBMITTER, b).statusCode());
        List<Integer> codes = parallel(tasks);
        assertThat(codes).as(codes.toString()).containsOnly(201, 409).filteredOn(c -> c == 201).hasSize(1);
        assertThat(Db.count("select count(*) from cs_case where id_value = ?", nin)).isEqualTo(1);
        assertThat(Db.count("select count(*) from cs_document d where d.case_id is not null and d.id in (" +
                String.join(",", bodies.stream().flatMap(x -> ((List<?>) x.get("documentIds")).stream()).map(x -> "'" + x + "'::uuid").toList()) + ")")).isEqualTo(2);
    }

    @Test @DisplayName("E2E-INT-16 concurrency: 6 simultaneous replays of one Idempotency-Key yield one case and no server error")
    void concurrentSameKey() {
        String key = "e2e-" + UUID.randomUUID();
        Map<String, Object> b = body();
        List<Callable<Response>> tasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) tasks.add(() -> Api.createCase(Users.SUBMITTER, b, key));
        List<Response> rs = parallel(tasks);
        List<Integer> codes = rs.stream().map(Response::statusCode).toList();
        assertThat(codes).as(codes.toString()).doesNotContain(500, 502, 503);
        assertThat(Db.count("select count(*) from cs_case where idempotency_key = ?", key)).isEqualTo(1);
        assertThat(codes).as("at least the winner succeeded").contains(201);
    }

    @Test @DisplayName("E2E-INT-17 date of birth: valid, leap day, invalid format, impossible date")
    void dateOfBirth() {
        Map<String, Object> b = body(); b.put("dateOfBirth", "2000-02-29");
        Response r = create(Users.SUBMITTER, b);
        assertThat(r.statusCode()).as(r.asString()).isEqualTo(201);
        assertThat(Db.caseRow(r.path("applicationId")).get("date_of_birth").toString()).isEqualTo("2000-02-29");
        for (String bad : new String[]{"2001-02-29", "17/05/1990", "1990-13-01", "abc"}) {
            b = body(); b.put("dateOfBirth", bad);
            assertThat(create(Users.SUBMITTER, b).statusCode()).as(bad).isEqualTo(400);
        }
    }

    @Test @DisplayName("E2E-INT-18 application ids are unique and strictly increasing")
    void applicationIds() {
        long prev = -1;
        for (int i = 0; i < 5; i++) {
            String app = Flow.submitNin().appId();
            long seq = Long.parseLong(app.substring(app.lastIndexOf('-') + 1));
            assertThat(seq).isGreaterThan(prev); prev = seq;
        }
    }

    @Test @DisplayName("E2E-INT-19 reference-data driven rules: DOB_MANDATORY setting changes behaviour without a restart")
    void dobMandatorySetting() {
        List<Map<String, Object>> all = Api.refData(Users.ADMIN, "SETTING");
        Map<String, Object> cur = all.stream().filter(m -> "DOB_MANDATORY".equals(m.get("code"))).findFirst().orElseThrow();
        Map<String, Object> restore = new LinkedHashMap<>(); restore.put("label", cur.get("label")); restore.put("active", cur.get("active")); restore.put("sortOrder", cur.get("sortOrder")); restore.put("meta", cur.get("meta"));
        try {
            Map<String, Object> on = new LinkedHashMap<>(restore); on.put("label", "true");      // a setting's value is stored in its label
            Api.as(Users.ADMIN).contentType("application/json").body(Json.write(on)).put("/admin/ref-data/SETTING/DOB_MANDATORY").then().statusCode(200);
            Response r = create(Users.SUBMITTER, body());
            assertThat(r.statusCode()).as("DOB now mandatory: " + r.asString()).isEqualTo(422);
            assertThat(r.path("details").toString()).contains("dateOfBirth");
        } finally {
            Api.as(Users.ADMIN).contentType("application/json").body(Json.write(restore)).put("/admin/ref-data/SETTING/DOB_MANDATORY").then().statusCode(200);
        }
        assertThat(create(Users.SUBMITTER, body()).statusCode()).as("restored").isEqualTo(201);
    }

    @Test @DisplayName("E2E-INT-20 submit with more than the configured number of files (UPLOAD_MAX_FILES=10) must be rejected")
    @Tag("defect")
    void tooManyFiles() {
        List<String> ids = new ArrayList<>(docs(Users.SUBMITTER));
        for (int i = 0; i < 10; i++) ids.add(Api.uploadOk(Users.SUBMITTER, "SUBMISSION|OTHER_SUPPORTING_DOCUMENTS"));
        Response r = create(Users.SUBMITTER, TestData.caseBody("NIN", TestData.nin(), ids));
        assertThat(r.statusCode()).as("12 files against a limit of 10").isEqualTo(422);
    }
}
