package ug.go.nira.cancellation.cases;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import ug.go.nira.cancellation.common.ApiException;
import ug.go.nira.cancellation.integration.*;
import ug.go.nira.cancellation.security.Actor;

/**
 * Runs against a real PostgreSQL given by CS_TEST_DB_URL (jdbc:postgresql://host:port/db), CS_TEST_DB_USER, CS_TEST_DB_PASSWORD.
 * Each run uses its own schema. Skipped when the variable is absent (no Docker/Testcontainers in the build sandbox).
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "CS_TEST_DB_URL", matches = ".+")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class WorkflowIT {
    static final String SCHEMA = "it_" + Long.toHexString(System.nanoTime());

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        String url = System.getenv().getOrDefault("CS_TEST_DB_URL", "jdbc:postgresql://localhost/x");
        r.add("spring.datasource.url", () -> url + "?currentSchema=" + SCHEMA);
        r.add("spring.datasource.username", () -> System.getenv().getOrDefault("CS_TEST_DB_USER", "postgres"));
        r.add("spring.datasource.password", () -> System.getenv().getOrDefault("CS_TEST_DB_PASSWORD", ""));
        r.add("spring.flyway.default-schema", () -> SCHEMA);
        r.add("spring.flyway.schemas", () -> SCHEMA);
        r.add("spring.flyway.create-schemas", () -> "true");
        r.add("cancellation.directory.type", () -> "test");
        r.add("cancellation.integration.mode", () -> "test");
        r.add("cancellation.storage.path", () -> System.getProperty("java.io.tmpdir") + "/cs-it-docs");
    }

    static final List<String> SENT = Collections.synchronizedList(new ArrayList<>());

    @TestConfiguration
    static class Cfg {
        @Bean UserDirectory directory() {
            record U(String id, String name, String unit, String role) {}
            List<U> us = List.of(new U("lo-1", "Legal One", null, "CAN_LEGAL_OFFICER"), new U("lo-2", "Legal Two", null, "CAN_LEGAL_OFFICER"),
                    new U("sup-1", "Supervisor", null, "CAN_LEGAL_SUPERVISOR"), new U("do-a", "District A", "DISTRICT_1", "CAN_DISTRICT_OFFICER"),
                    new U("ed-1", "Exec Director", null, "CAN_EXECUTIVE_DIRECTOR"), new U("sub-1", "Submitter", null, "CAN_STOPLIST_SUBMITTER"));
            return new UserDirectory() {
                public List<DirUser> usersInRole(String role, String unit) {
                    return us.stream().filter(u -> u.role().equals(role) && (unit == null || unit.equals(u.unit()))).map(u -> new DirUser(u.id(), u.name(), u.unit())).sorted(Comparator.comparing(DirUser::id)).toList();
                }
                public Optional<DirUser> find(String id) { return us.stream().filter(u -> u.id().equals(id)).findFirst().map(u -> new DirUser(u.id(), u.name(), u.unit())); }
            };
        }
        @Bean Gateways.IdentityLookup idl() { return (t, v) -> new Gateways.IdentityInfo(!v.startsWith("MISSING"), null, "ACTIVE"); }
        @Bean Gateways.IdLifecycle life() {
            return new Gateways.IdLifecycle() {
                public void setStopListed(String t, String v, String a) { SENT.add("STOPLIST:" + a); }
                public void deactivate(String t, String v, String a) { SENT.add("DEACTIVATE:" + a); }
                public void reactivate(String t, String v, String a) { SENT.add("REACTIVATE:" + a); }
                public void sendStatus(String t, String v, String a, String s) { SENT.add("STATUS:" + a + ":" + s); }
            };
        }
        @Bean Gateways.Notifier notifier() { return (ch, to, subj, body) -> SENT.add("NOTIFY:" + ch); }
    }

    @MockitoBean JwtDecoder jwtDecoder;
    @Autowired CaseService cases; @Autowired ActionEngine engine; @Autowired JdbcClient jdbc; @Autowired RefData refs;
    @Autowired TimerJob timers; @Autowired ug.go.nira.cancellation.integration.OutboxDispatcher outbox;

    static final Actor SUB = new Actor("sub-1", "Submitter", Set.of("STOPLIST_SUBMITTER"));
    static final Actor LO1 = new Actor("lo-1", "Legal One", Set.of("LEGAL_OFFICER"));
    static final Actor LO2 = new Actor("lo-2", "Legal Two", Set.of("LEGAL_OFFICER"));
    static final Actor SUP = new Actor("sup-1", "Supervisor", Set.of("LEGAL_SUPERVISOR"));
    static final Actor DO_A = new Actor("do-a", "District A", Set.of("DISTRICT_OFFICER"));
    static final Actor ED = new Actor("ed-1", "Exec Director", Set.of("EXECUTIVE_DIRECTOR"));
    static final Actor ADMIN = new Actor("adm-1", "Admin", Set.of("SYSTEM_ADMIN"));
    static int counter = 0;

    UUID stagedDoc(String code) {
        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO cs_document(id, doc_type, file_name, content_type, size_bytes, object_key, checksum_sha256, uploaded_by) VALUES (:id,:t,'x.pdf','application/pdf',1,:k,:s,'sub-1')")
                .param("id", id).param("t", code).param("k", "k/" + id).param("s", "0".repeat(64)).update();
        return id;
    }
    List<UUID> docsFor(String stage) { return refs.mandatoryDocs(stage, "NIN").stream().map(this::stagedDoc).toList(); }

    CaseRow newCase() {
        String nin = String.format("CM%012d", ++counter);
        return cases.create(new CaseService.CreateCaseRequest("NIN", nin, LocalDate.of(1990, 1, 1), "MULTIPLE_REGISTRATION", null, "CMI", null,
                "a@example.org", "+256", "700000000", docsFor("SUBMISSION"), true), null, SUB);
    }
    CaseRow act(CaseRow c, Actor who, String action, String comment, Map<String, Object> data, List<UUID> docs) {
        return engine.execute(c.id(), action, c.version(), who, new ActionEngine.ActionRequest(comment, data, docs));
    }
    CaseRow reload(CaseRow c) { return cases.byApplicationId(c.applicationId()); }
    Actor ownerOf(CaseRow c) { return c.assignedToId().equals("lo-1") ? LO1 : LO2; }
    ApiException expect(Runnable r) { return assertThrows(ApiException.class, r::run); }

    @Test @Order(1)
    void intakeAssignsLegalOfficerAndStartsReview() {
        CaseRow c = newCase();
        assertEquals("UNDER_REVIEW", c.status());
        assertTrue(Set.of("lo-1", "lo-2").contains(c.assignedToId()));
        assertEquals("LEGAL_OFFICER", c.assignedToRole());
        assertEquals(2, jdbc.sql("SELECT count(*) FROM cs_case_event WHERE case_id=:id").param("id", c.id()).query(Long.class).single());
        assertEquals(2, jdbc.sql("SELECT count(*) FROM cs_outbox WHERE case_id=:id AND kind='HOOK'").param("id", c.id()).query(Long.class).single());
    }

    @Test @Order(2)
    void roundRobinAlternatesAndSecondOpenCaseIsRejected() {
        CaseRow a = newCase(), b = newCase();
        assertNotEquals(a.assignedToId(), b.assignedToId());
        var ex = assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () ->
                cases.create(new CaseService.CreateCaseRequest("NIN", a.idValue(), null, "MULTIPLE_REGISTRATION", null, "CMI", null, null, null, null, docsFor("SUBMISSION"), true), null, SUB));
        assertTrue(ex.getMostSpecificCause().getMessage().contains("uq_cs_case_open_id"));
    }

    @Test @Order(3)
    void idempotencyKeyReturnsSameCase() {
        String nin = String.format("CM%012d", ++counter);
        var req = new CaseService.CreateCaseRequest("NIN", nin, null, "MULTIPLE_REGISTRATION", null, "CMI", null, null, null, null, docsFor("SUBMISSION"), true);
        CaseRow a = cases.create(req, "idem-key-0001", SUB);
        CaseRow b = cases.create(req, "idem-key-0001", SUB);
        assertEquals(a.applicationId(), b.applicationId());
    }

    @Test @Order(4)
    void validationErrorsAreReported() {
        var bad = new CaseService.CreateCaseRequest("NIN", "CM000000000999", null, "OTHER", null, "OTHER", null, null, null, null, List.of(), false);
        ApiException e = expect(() -> cases.create(bad, null, SUB));
        assertEquals("VALIDATION", e.code());
        assertTrue(e.details().stream().anyMatch(d -> d.startsWith("reasonComment")));
        assertTrue(e.details().stream().anyMatch(d -> d.startsWith("requestingEntityOther")));
        assertTrue(e.details().stream().anyMatch(d -> d.startsWith("termsAccepted")));
        assertEquals("ID_NOT_FOUND", expect(() -> cases.create(new CaseService.CreateCaseRequest("NIN", "MISSING1", null, "MULTIPLE_REGISTRATION", null, "CMI", null, null, null, null, docsFor("SUBMISSION"), true), null, SUB)).code());
    }

    @Test @Order(5)
    void onlyTheAssigneeMayActAndStaleVersionsAreRejected() {
        CaseRow c = newCase();
        Actor other = c.assignedToId().equals("lo-1") ? LO2 : LO1;
        assertEquals("FORBIDDEN", expect(() -> act(c, other, "ISSUE_NOTICE", null, Map.of(), null)).code());
        assertEquals("FORBIDDEN", expect(() -> act(c, SUB, "ISSUE_NOTICE", null, Map.of(), null)).code());
        CaseRow after = act(c, ownerOf(c), "ISSUE_NOTICE", "go", Map.of(), null);
        assertEquals("STALE_VERSION", expect(() -> engine.execute(c.id(), "ESCALATE", c.version(), ownerOf(c), new ActionEngine.ActionRequest(null, Map.of("escalationReason", "MATTER_REQUIRING_HIGHER_LEVEL_APPROVAL"), null))).code());
        assertEquals("NOTICE_ISSUED", after.status());
    }

    @Test @Order(6)
    void noticePathGuardsExtensionAndAutoExpiry() {
        CaseRow c = newCase(); Actor lo = ownerOf(c);
        c = act(c, lo, "ISSUE_NOTICE", null, Map.of(), null);
        assertEquals(180, jdbc.sql("SELECT date_part('day', due_at - opened_at)::int FROM cs_stage_record WHERE case_id=:id AND stage_code='NOTICE'").param("id", c.id()).query(Integer.class).single());
        final CaseRow n1 = c;
        assertEquals("GUARD_FAILED", expect(() -> act(n1, lo, "CANCEL_RECORD", null, Map.of(), null)).code());   // service not recorded yet
        c = act(c, lo, "RECORD_NOTICE_SERVICE", null, Map.of("served", true), null);
        c = act(c, lo, "KEEP_PENDING_NOTICE", null, Map.of(), null);
        assertEquals("NOTICE_PENDING", c.status());
        assertEquals(240, jdbc.sql("SELECT date_part('day', due_at - opened_at)::int FROM cs_stage_record WHERE case_id=:id AND stage_code='NOTICE'").param("id", c.id()).query(Integer.class).single());
        final CaseRow n2 = c;
        assertEquals("NOT_ALLOWED_IN_STATUS", expect(() -> act(n2, lo, "KEEP_PENDING_NOTICE", null, Map.of(), null)).code());  // +60 only once

        jdbc.sql("UPDATE cs_stage_record SET due_at = now() - interval '1 hour' WHERE case_id=:id AND state='OPEN'").param("id", c.id()).update();
        assertTrue(timers.runOnce() >= 1);
        c = reload(c);
        assertEquals("AUTO_CANCELLED", c.status());
        assertEquals(1, jdbc.sql("SELECT count(*) FROM cs_outbox WHERE case_id=:id AND payload->>'hook'='DEACTIVATE_ID'").param("id", c.id()).query(Long.class).single());
    }

    @Test @Order(7)
    void districtReviewReturnsToTheOriginalLegalOfficer() {
        CaseRow c = newCase(); Actor lo = ownerOf(c);
        c = act(c, lo, "FORWARD_DISTRICT", null, Map.of("unitCode", "DISTRICT_1"), null);
        assertEquals("DISTRICT_REVIEW", c.status());
        assertEquals("do-a", c.assignedToId());
        final CaseRow d = c;
        assertEquals("DOCUMENTS_REQUIRED", expect(() -> act(d, DO_A, "SUBMIT_TO_LEGAL", "done", Map.of(), null)).code());
        assertEquals("VALIDATION", expect(() -> act(d, DO_A, "SUBMIT_TO_LEGAL", " ", Map.of(), docsFor("DISTRICT"))).code());
        c = act(c, DO_A, "SUBMIT_TO_LEGAL", "verified", Map.of(), docsFor("DISTRICT"));
        assertEquals("DISTRICT_REVIEW_COMPLETED", c.status());
        assertEquals(lo.id(), c.assignedToId());
    }

    @Test @Order(8)
    void escalationGoesToSupervisorWhoCanCancelWithReason() {
        CaseRow c = newCase(); Actor lo = ownerOf(c);
        c = act(c, lo, "ESCALATE", "unsure", Map.of("escalationReason", "MATTER_REQUIRING_HIGHER_LEVEL_APPROVAL"), null);
        assertEquals("ESCALATED", c.status());
        assertEquals("sup-1", c.assignedToId());
        final CaseRow e = c;
        assertEquals("VALIDATION", expect(() -> act(e, SUP, "CANCEL_DEFECT", null, Map.of(), null)).code());  // reason and card surrender required
        c = act(c, SUP, "CANCEL_DEFECT", null, Map.of("defectReason", firstCode("DEFECT_REASON"), "cardSurrender", firstCode("CARD_SURRENDER")), null);
        assertEquals("CANCELLED", c.status());
        assertNull(c.closedAt(), "cancelled stays open so a reversal is possible");
    }

    @Test @Order(9)
    void reversalWithAndWithoutReRegistration() {
        CaseRow c = cancelledCase(); Actor lo = ownerOf(c);
        Map<String, Object> d = Map.of("reversalReason", firstCode("REVERSAL_REASON"), "reRegistrationRequired", false);
        c = act(c, lo, "REQUEST_REVERSAL", "wrongly cancelled", d, docsFor("REVERSAL"));
        assertEquals("REVERSAL_PENDING", c.status());
        assertEquals("ed-1", c.assignedToId());
        final CaseRow r = c;
        assertEquals("GUARD_FAILED", expect(() -> act(r, ED, "ED_APPROVE_REREG", null, Map.of(), null)).code());
        c = act(c, ED, "ED_APPROVE", null, Map.of(), null);
        assertEquals("REVERSAL_APPROVED", c.status());
        assertNotNull(c.closedAt());

        CaseRow c2 = cancelledCase();
        c2 = act(c2, ownerOf(c2), "REQUEST_REVERSAL", "x", Map.of("reversalReason", firstCode("REVERSAL_REASON"), "reRegistrationRequired", true), docsFor("REVERSAL"));
        c2 = act(c2, ED, "ED_APPROVE_REREG", null, Map.of(), null);
        assertEquals("RE_REGISTRATION_PENDING", c2.status());
        c2 = engine.execute(c2.id(), "REREG_APPROVED", null, Actor.SYSTEM, new ActionEngine.ActionRequest(null, null, null));
        assertEquals("REVERSAL_APPROVED", c2.status());
    }

    @Test @Order(10)
    void queuesAreScopedAndAdminCanReassign() {
        CaseRow c = newCase();
        long mine = cases.queues(ownerOf(c)).stream().filter(q -> q.code().equals("REVIEW")).findFirst().orElseThrow().count();
        assertTrue(mine >= 1);
        assertTrue(cases.queueCases("REVIEW", ownerOf(c), 0, 50).items().stream().anyMatch(i -> i.applicationId().equals(c.applicationId())));
        assertTrue(cases.queues(SUB).stream().noneMatch(q -> q.code().equals("REVIEW")));
        Actor other = ownerOf(c).id().equals("lo-1") ? LO2 : LO1;
        CaseRow r = act(c, ADMIN, "ADMIN_REASSIGN", "workload", Map.of("assigneeId", other.id()), null);
        assertEquals(other.id(), r.assignedToId());
        assertTrue(cases.detail(c.applicationId(), other).actions().stream().anyMatch(a -> a.code().equals("ISSUE_NOTICE") && a.enabled()));
        assertThrows(ApiException.class, () -> cases.detail(c.applicationId(), SUB.id().equals("x") ? SUB : new Actor("nobody", "N", Set.of("STOPLIST_SUBMITTER"))));
    }

    @Test @Order(11)
    void outboxDeliversHooksAndNotificationsOnce() {
        newCase();
        SENT.clear();
        int total = 0, n;
        while ((n = outbox.runOnce()) > 0) total += n;
        assertTrue(total > 0);
        assertTrue(SENT.stream().anyMatch(s -> s.startsWith("STOPLIST:")));
        assertEquals(0, jdbc.sql("SELECT count(*) FROM cs_outbox WHERE state IN ('PENDING','FAILED','DEAD')").query(Long.class).single());
        SENT.clear();
        assertEquals(0, outbox.runOnce());
    }

    @Test @Order(12)
    void eventLogIsAppendOnly() {
        CaseRow c = newCase();
        assertThrows(Exception.class, () -> jdbc.sql("UPDATE cs_case_event SET comment='x' WHERE case_id=:id").param("id", c.id()).update());
        assertThrows(Exception.class, () -> jdbc.sql("DELETE FROM cs_case_event WHERE case_id=:id").param("id", c.id()).update());
    }

    CaseRow cancelledCase() {
        CaseRow c = newCase(); Actor lo = ownerOf(c);
        c = act(c, lo, "ISSUE_NOTICE", null, Map.of(), null);
        c = act(c, lo, "RECORD_NOTICE_SERVICE", null, Map.of("served", true), null);
        return act(c, lo, "CANCEL_RECORD", null, Map.of(), null);
    }
    String firstCode(String type) { return jdbc.sql("SELECT code FROM cs_ref_data WHERE type=:t AND active ORDER BY sort_order, code LIMIT 1").param("t", type).query(String.class).single(); }
}
