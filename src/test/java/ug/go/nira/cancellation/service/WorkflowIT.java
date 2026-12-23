package ug.go.nira.cancellation.service;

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
import ug.go.nira.cancellation.domain.CaseEntity;
import ug.go.nira.cancellation.dto.Dtos.*;
import ug.go.nira.cancellation.repository.CaseRepository;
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
        ug.go.nira.cancellation.support.TestDb.create(url, System.getenv().getOrDefault("CS_TEST_DB_USER", "postgres"), System.getenv().getOrDefault("CS_TEST_DB_PASSWORD", ""), SCHEMA);
        r.add("spring.datasource.url", () -> url + "?currentSchema=" + SCHEMA);
        r.add("spring.datasource.username", () -> System.getenv().getOrDefault("CS_TEST_DB_USER", "postgres"));
        r.add("spring.datasource.password", () -> System.getenv().getOrDefault("CS_TEST_DB_PASSWORD", ""));
        r.add("spring.datasource.hikari.schema", () -> SCHEMA);
        r.add("cancellation.directory.type", () -> "test");
        r.add("cancellation.integration.mode", () -> "test");
        r.add("cancellation.storage.path", () -> System.getProperty("java.io.tmpdir") + "/cs-it-docs");
    }

    /** Users treated as inactive (not returned by the directory), to exercise the no-officer and leaver cases. */
    static final Set<String> OFF = java.util.concurrent.ConcurrentHashMap.newKeySet();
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
                    return us.stream().filter(u -> !OFF.contains(u.id()) && u.role().equals(role) && (unit == null || unit.equals(u.unit()))).map(u -> new DirUser(u.id(), u.name(), u.unit())).sorted(Comparator.comparing(DirUser::id)).toList();
                }
                public Optional<DirUser> find(String id) { return us.stream().filter(u -> u.id().equals(id)).findFirst().map(u -> new DirUser(u.id(), u.name(), u.unit())); }
            };
        }
        @Bean Gateways.IdentityRegistry idr() { return v -> v.startsWith("MISSING") ? Optional.empty() : Optional.of(new Gateways.IdentityRecord("NIN", v, "ACTIVE", null)); }
        @Bean Gateways.IdentityLookup idl() { return (t, v) -> new Gateways.IdentityInfo(!v.startsWith("MISSING"), null, "ACTIVE"); }
        @Bean Gateways.IdLifecycle life() {
            return new Gateways.IdLifecycle() {
                public void setStopListed(String t, String v, String a) { SENT.add("STOPLIST:" + a); }
                public void deactivate(String t, String v, String a) { SENT.add("DEACTIVATE:" + a); }
                public void reactivate(String t, String v, String a) { SENT.add("REACTIVATE:" + a); }
                public void clearStopList(String t, String v, String a) { SENT.add("CLEARSTOP:" + a); }
                public void sendStatus(String t, String v, String a, String s) { SENT.add("STATUS:" + a + ":" + s); }
            };
        }
        @Bean Gateways.Notifier notifier() { return (ch, to, subj, body) -> SENT.add("NOTIFY:" + ch); }
    }

    @org.springframework.beans.factory.annotation.Value("${cancellation.timers.interview-validity-days}") int interviewDays;
    @MockitoBean JwtDecoder jwtDecoder;
    @Autowired CaseService cases; @Autowired ActionService engine; @Autowired QueueService queueSvc; @Autowired ReferenceDataService refs;
    @Autowired TimerService timers; @Autowired UnassignedCaseService unassignedCases; @Autowired OutboxService outbox; @Autowired CaseRepository caseRepo; @Autowired IdentityService identity; @Autowired JdbcClient jdbc; @Autowired ug.go.nira.cancellation.storage.ObjectStore store;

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
        try { store.put("staged/" + id, new java.io.ByteArrayInputStream("%PDF-test".getBytes())); } catch (java.io.IOException e) { throw new RuntimeException(e); }
        jdbc.sql("INSERT INTO cs_document(id, doc_type, file_name, content_type, size_bytes, object_key, checksum_sha256, uploaded_by) VALUES (:id,:t,'x.pdf','application/pdf',1,:k,:s,'sub-1')")
                .param("id", id).param("t", code).param("k", "staged/" + id).param("s", "0".repeat(64)).update();
        return id;
    }
    List<UUID> docsFor(String stage) { return refs.mandatoryDocuments(stage, "NIN").stream().map(this::stagedDoc).toList(); }

    CaseEntity create(CreateCaseRequest req, String key) {
        return caseRepo.findByApplicationId(cases.create(SUB, req, key).applicationId()).orElseThrow();
    }
    CreateCaseRequest request(String nin, List<UUID> docs) {
        return new CreateCaseRequest("NIN", nin, null, "MULTIPLE_REGISTRATION", null, "CMI", null, null, null, null, docs, true);
    }
    CaseEntity newCase() {
        String nin = String.format("CM%012d", ++counter);
        return create(new CreateCaseRequest("NIN", nin, LocalDate.of(1990, 1, 1), "MULTIPLE_REGISTRATION", null, "CMI", null,
                "a@example.org", "+256", "700000000", docsFor("SUBMISSION"), true), null);
    }
    CaseEntity act(CaseEntity c, Actor who, String action, String comment, Map<String, Object> data, List<UUID> docs) {
        return engine.execute(c.getId(), action, c.getVersion(), who, new ActionInput(comment, data, docs));
    }
    CaseEntity reload(CaseEntity c) { return caseRepo.findByApplicationId(c.getApplicationId()).orElseThrow(); }
    Actor ownerOf(CaseEntity c) { return c.getAssignedToId().equals("lo-1") ? LO1 : LO2; }
    ApiException expect(Runnable r) { return assertThrows(ApiException.class, r::run); }
    boolean inQueue(Actor who, String queue, String applicationId) {
        return queueSvc.cases(who, queue, 0, 100, applicationId, null, null).items().stream().anyMatch(i -> i.applicationId().equals(applicationId));
    }

    @Test @Order(1)
    void intakeAssignsLegalOfficerAndStartsReview() {
        CaseEntity c = newCase();
        assertEquals("UNDER_REVIEW", c.getStatus());
        assertTrue(Set.of("lo-1", "lo-2").contains(c.getAssignedToId()));
        assertEquals("LEGAL_OFFICER", c.getAssignedToRole());
        assertEquals(2, jdbc.sql("SELECT count(*) FROM cs_case_event WHERE case_id=:id").param("id", c.getId()).query(Long.class).single());
        assertEquals(2, jdbc.sql("SELECT count(*) FROM cs_outbox WHERE case_id=:id AND kind='HOOK'").param("id", c.getId()).query(Long.class).single());
    }

    @Test @Order(2)
    void roundRobinAlternatesAndSecondOpenCaseIsRejected() {
        CaseEntity a = newCase(), b = newCase();
        assertNotEquals(a.getAssignedToId(), b.getAssignedToId());
        var ex = assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () ->
                cases.create(SUB, request(a.getIdValue(), docsFor("SUBMISSION")), null));
        assertTrue(ex.getMostSpecificCause().getMessage().contains("uq_cs_case_open_id"));
        // Validate already says so, before the person fills in the form
        assertEquals("ALREADY_OPEN", identity.validate(SUB, new IdValidationRequest(" " + a.getIdValue().toLowerCase() + " ", null)).status());
        assertEquals("VALID", identity.validate(SUB, new IdValidationRequest(String.format("CM%012d", 999_999), null)).status());
    }

    @Test @Order(3)
    void idempotencyKeyReturnsSameCase() {
        String nin = String.format("CM%012d", ++counter);
        var req = request(nin, docsFor("SUBMISSION"));
        CaseOutcome a = cases.create(SUB, req, "idem-key-0001");
        CaseOutcome b = cases.create(SUB, req, "idem-key-0001");
        assertEquals(a.applicationId(), b.applicationId());
    }

    @Test @Order(4)
    void validationErrorsAreReported() {
        var bad = new CreateCaseRequest("NIN", "CM000000000999", null, "OTHER", null, "OTHER", null, null, null, null, List.of(), false);
        ApiException e = expect(() -> cases.create(SUB, bad, null));
        assertEquals("VALIDATION", e.code());
        assertTrue(e.details().stream().anyMatch(d -> d.startsWith("reasonComment")));
        assertTrue(e.details().stream().anyMatch(d -> d.startsWith("requestingEntityOther")));
        assertTrue(e.details().stream().anyMatch(d -> d.startsWith("termsAccepted")));
        assertEquals("ID_NOT_FOUND", expect(() -> cases.create(SUB, request("MISSING1", docsFor("SUBMISSION")), null)).code());
    }

    @Test @Order(5)
    void onlyTheAssigneeMayActAndStaleVersionsAreRejected() {
        CaseEntity c = newCase();
        Actor other = c.getAssignedToId().equals("lo-1") ? LO2 : LO1;
        assertEquals("FORBIDDEN", expect(() -> act(c, other, "ISSUE_NOTICE", null, Map.of(), null)).code());
        assertEquals("FORBIDDEN", expect(() -> act(c, SUB, "ISSUE_NOTICE", null, Map.of(), null)).code());
        CaseEntity after = act(c, ownerOf(c), "ISSUE_NOTICE", "go", Map.of(), null);
        assertEquals("STALE_VERSION", expect(() -> engine.execute(c.getId(), "ESCALATE", c.getVersion(), ownerOf(c), new ActionInput(null, Map.of("escalationReason", "MATTER_REQUIRING_HIGHER_LEVEL_APPROVAL"), null))).code());
        assertEquals("NOTICE_ISSUED", after.getStatus());
    }

    @Test @Order(6)
    void noticePathGuardsExtensionAndAutoExpiry() {
        CaseEntity c = newCase(); Actor lo = ownerOf(c);
        c = act(c, lo, "ISSUE_NOTICE", null, Map.of(), null);
        assertEquals(180, jdbc.sql("SELECT date_part('day', due_at - opened_at)::int FROM cs_stage_record WHERE case_id=:id AND stage_code='NOTICE'").param("id", c.getId()).query(Integer.class).single());
        final CaseEntity n1 = c;
        assertEquals("GUARD_FAILED", expect(() -> act(n1, lo, "CANCEL_RECORD", null, Map.of(), null)).code());   // service not recorded yet
        // not served: the publication date cannot be in the future, and the newspaper publication is required (shown to the UI)
        ApiException future = expect(() -> act(n1, lo, "RECORD_NOTICE_SERVICE", null,
                Map.of("served", false, "publicationName", "New Vision", "publicationDate", LocalDate.now().plusDays(2).toString()), null));
        assertTrue(future.details().stream().anyMatch(d -> d.startsWith("publicationDate: cannot be in the future")));
        assertEquals("DOCUMENTS_REQUIRED", expect(() -> act(n1, lo, "RECORD_NOTICE_SERVICE", null,
                Map.of("served", false, "publicationName", "New Vision", "publicationDate", LocalDate.now().toString()), null)).code());
        var option = cases.detail(lo, c.getApplicationId()).actions().stream().filter(a -> a.code().equals("RECORD_NOTICE_SERVICE")).findFirst().orElseThrow();
        assertEquals(List.of("NEWSPAPER_PUBLICATION"), option.documentWhen().categories());
        c = act(c, lo, "RECORD_NOTICE_SERVICE", null, Map.of("served", true), null);
        c = act(c, lo, "KEEP_PENDING_NOTICE", null, Map.of(), null);
        assertEquals("NOTICE_PENDING", c.getStatus());
        assertEquals(240, jdbc.sql("SELECT date_part('day', due_at - opened_at)::int FROM cs_stage_record WHERE case_id=:id AND stage_code='NOTICE'").param("id", c.getId()).query(Integer.class).single());
        final CaseEntity n2 = c;
        assertEquals("NOT_ALLOWED_IN_STATUS", expect(() -> act(n2, lo, "KEEP_PENDING_NOTICE", null, Map.of(), null)).code());  // +60 only once

        jdbc.sql("UPDATE cs_stage_record SET due_at = now() - interval '1 hour' WHERE case_id=:id AND state='OPEN'").param("id", c.getId()).update();
        assertTrue(timers.fireDueTimers() >= 1);
        c = reload(c);
        assertEquals("AUTO_CANCELLED", c.getStatus());
        assertEquals(1, jdbc.sql("SELECT count(*) FROM cs_outbox WHERE case_id=:id AND payload->>'hook'='DEACTIVATE_ID'").param("id", c.getId()).query(Long.class).single());
    }

    @Test @Order(7)
    void districtReviewReturnsToTheOriginalLegalOfficer() {
        CaseEntity c = newCase(); Actor lo = ownerOf(c);
        c = act(c, lo, "FORWARD_DISTRICT", null, Map.of("unitCode", "DISTRICT_1"), null);
        assertEquals("DISTRICT_REVIEW", c.getStatus());
        assertEquals("do-a", c.getAssignedToId());
        final CaseEntity d = c;
        assertEquals("DOCUMENTS_REQUIRED", expect(() -> act(d, DO_A, "SUBMIT_TO_LEGAL", "done", Map.of(), null)).code());
        assertEquals("VALIDATION", expect(() -> act(d, DO_A, "SUBMIT_TO_LEGAL", " ", Map.of(), docsFor("DISTRICT"))).code());
        c = act(c, DO_A, "SUBMIT_TO_LEGAL", "verified", Map.of(), docsFor("DISTRICT"));
        assertEquals("DISTRICT_REVIEW_COMPLETED", c.getStatus());
        assertEquals(lo.id(), c.getAssignedToId());
    }

    @Test @Order(8)
    void escalationGoesToSupervisorWhoCanCancelWithReason() {
        CaseEntity c = newCase(); Actor lo = ownerOf(c);
        c = act(c, lo, "ESCALATE", "unsure", Map.of("escalationReason", "MATTER_REQUIRING_HIGHER_LEVEL_APPROVAL"), null);
        assertEquals("ESCALATED", c.getStatus());
        assertEquals("sup-1", c.getAssignedToId());
        final CaseEntity e = c;
        assertEquals("VALIDATION", expect(() -> act(e, SUP, "CANCEL_DEFECT", null, Map.of(), null)).code());  // reason and card surrender required
        c = act(c, SUP, "CANCEL_DEFECT", null, Map.of("defectReason", firstCode("DEFECT_REASON"), "cardSurrender", firstCode("CARD_SURRENDER")), null);
        assertEquals("CANCELLED", c.getStatus());
        assertNull(c.getClosedAt(), "cancelled stays open so a reversal is possible");
    }

    @Test @Order(9)
    void reversalWithAndWithoutReRegistration() {
        CaseEntity c = cancelledCase(); Actor lo = ownerOf(c);
        Map<String, Object> d = Map.of("reversalReason", firstCode("REVERSAL_REASON"), "reRegistrationRequired", false);
        c = act(c, lo, "REQUEST_REVERSAL", "wrongly cancelled", d, docsFor("REVERSAL"));
        assertEquals("REVERSAL_PENDING", c.getStatus());
        assertEquals("ed-1", c.getAssignedToId());
        String app = c.getApplicationId();
        var listed = queueSvc.cases(ED, "REVERSAL_DECISION", 0, 100, app, null, null).items().stream().filter(i -> i.applicationId().equals(app)).findFirst().orElseThrow();
        assertEquals(d.get("reversalReason"), listed.reversalReasonCode(), "the Director's list carries the reversal reason");
        final CaseEntity r = c;
        assertEquals("GUARD_FAILED", expect(() -> act(r, ED, "ED_APPROVE_REREG", null, Map.of(), null)).code());
        c = act(c, ED, "ED_APPROVE", null, Map.of(), null);
        assertEquals("REVERSAL_APPROVED", c.getStatus());
        assertNotNull(c.getClosedAt());

        CaseEntity c2 = cancelledCase();
        c2 = act(c2, ownerOf(c2), "REQUEST_REVERSAL", "x", Map.of("reversalReason", firstCode("REVERSAL_REASON"), "reRegistrationRequired", true), docsFor("REVERSAL"));
        c2 = act(c2, ED, "ED_APPROVE_REREG", null, Map.of(), null);
        assertEquals("RE_REGISTRATION_PENDING", c2.getStatus());
        c2 = engine.executeSystem(c2.getId(), "REREG_APPROVED");
        assertEquals("REVERSAL_APPROVED", c2.getStatus());
    }

    @Test @Order(10)
    void queuesAreScopedAndAdminCanReassign() {
        CaseEntity c = newCase();
        long mine = queueSvc.queues(ownerOf(c)).stream().filter(q -> q.code().equals("REVIEW")).findFirst().orElseThrow().count();
        assertTrue(mine >= 1);
        assertTrue(queueSvc.cases(ownerOf(c), "REVIEW", 0, 50, null, null, null).items().stream().anyMatch(i -> i.applicationId().equals(c.getApplicationId())));
        assertTrue(queueSvc.queues(SUB).stream().noneMatch(q -> q.code().equals("REVIEW")));
        Actor other = ownerOf(c).id().equals("lo-1") ? LO2 : LO1;
        // only an active user of the role the case waits on (Legal Officer) can take it
        ApiException wrongRole = assertThrows(ApiException.class, () -> act(c, ADMIN, "ADMIN_REASSIGN", "wrong role", Map.of("assigneeId", SUB.id()), null));
        assertEquals("INVALID_ASSIGNEE", wrongRole.code());
        CaseEntity r = act(reload(c), ADMIN, "ADMIN_REASSIGN", "workload", Map.of("assigneeId", other.id()), null);
        assertEquals(other.id(), r.getAssignedToId());
        assertTrue(cases.detail(other, c.getApplicationId()).actions().stream().anyMatch(a -> a.code().equals("ISSUE_NOTICE") && a.enabled()));
        assertThrows(ApiException.class, () -> cases.detail(new Actor("nobody", "N", Set.of("STOPLIST_SUBMITTER")), c.getApplicationId()));
    }

    @Test @Order(11)
    void outboxDeliversHooksAndNotificationsOnce() {
        newCase();
        SENT.clear();
        int total = 0, n;
        while ((n = outbox.deliverBatch()) > 0) total += n;
        assertTrue(total > 0);
        assertTrue(SENT.stream().anyMatch(s -> s.startsWith("STOPLIST:")));
        assertEquals(0, jdbc.sql("SELECT count(*) FROM cs_outbox WHERE state IN ('PENDING','FAILED','DEAD')").query(Long.class).single());
        SENT.clear();
        assertEquals(0, outbox.deliverBatch());
    }

    @Test @Order(12)
    void eventLogIsAppendOnly() {
        CaseEntity c = newCase();
        assertThrows(Exception.class, () -> jdbc.sql("UPDATE cs_case_event SET comment='x' WHERE case_id=:id").param("id", c.getId()).update());
        assertThrows(Exception.class, () -> jdbc.sql("DELETE FROM cs_case_event WHERE case_id=:id").param("id", c.getId()).update());
    }

    CaseEntity cancelledCase() {
        CaseEntity c = newCase(); Actor lo = ownerOf(c);
        c = act(c, lo, "ISSUE_NOTICE", null, Map.of(), null);
        c = act(c, lo, "RECORD_NOTICE_SERVICE", null, Map.of("served", true), null);
        return act(c, lo, "CANCEL_RECORD", null, Map.of(), null);
    }
    @Test @Order(90)
    void overlongContactFieldsAreRejectedAsValidationErrors() {
        String nin = String.format("CM%012d", ++counter);
        var req = new CreateCaseRequest("NIN", nin, null, "MULTIPLE_REGISTRATION", null, "CMI", null,
                "a".repeat(300) + "@example.org", "+256", "700000000", docsFor("SUBMISSION"), true);
        ApiException e = expect(() -> cases.create(SUB, req, null));
        assertEquals("VALIDATION", e.code());
        assertTrue(e.details().stream().anyMatch(d -> d.startsWith("contactEmail:")), e.details().toString());
    }
    String firstCode(String type) { return jdbc.sql("SELECT code FROM cs_ref_data WHERE type=:t AND active ORDER BY sort_order, code LIMIT 1").param("t", type).query(String.class).single(); }

    @Test @Order(99)
    void interviewFlagIsValidForTheConfiguredNumberOfDays() {
        CaseEntity c = newCase();
        c = act(c, ownerOf(c), "FLAG_INTERVIEW", "please attend", Map.of("interviewReason", "VERIFICATION_OF_CITIZENSHIP_STATUS"), List.of());
        long days = java.time.Duration.between(java.time.OffsetDateTime.now(), reload(c).getStageDueAt()).toHours() / 24;
        assertTrue(days == interviewDays || days == interviewDays - 1, "due in " + days + " days, expected " + interviewDays);
    }

    @Test @Order(98)
    void queueSearchAndFiltersRunOnTheServer() {
        CaseEntity c = newCase();
        Actor lo = ownerOf(c);
        java.util.function.Function<String[], Long> total = a -> queueSvc.cases(lo, "REVIEW", 0, 50, a[0], a[1], a[2]).total();
        String id = c.getApplicationId();
        assertTrue(total.apply(new String[]{id.substring(id.length() - 6), null, null}) >= 1, "partial request id");
        assertTrue(total.apply(new String[]{id.toLowerCase(), null, null}) >= 1, "id ignoring case");
        assertTrue(total.apply(new String[]{c.getIdValue(), null, null}) >= 1, "exact NIN");
        assertEquals(0, total.apply(new String[]{c.getIdValue().substring(0, 6), null, null}), "partial NIN must not match");
        assertEquals(0, total.apply(new String[]{"%", null, null}), "wildcards are literal");
        assertTrue(total.apply(new String[]{null, "MULTIPLE_REGISTRATION", "UNDER_REVIEW"}) >= 1);
        assertEquals(0, total.apply(new String[]{null, "FRAUD_REGISTRATION", null}), "other reason");
        assertEquals(0, total.apply(new String[]{null, null, "CANCELLED"}), "other status");
        assertTrue(queueSvc.statuses(lo, "REVIEW").contains("UNDER_REVIEW"));
        expect(() -> queueSvc.statuses(SUB, "REVIEW"));
        assertTrue(queueSvc.statuses(new Actor("sup-1", "S", Set.of("LEGAL_SUPERVISOR")), "ALL").size() > 5, "an unrestricted queue lists every status");
    }

    @Test @Order(97)
    void documentsAreFiledUnderTheirCaseWhenTheCaseIsCreated() {
        CaseEntity c = newCase();
        var keys = jdbc.sql("select object_key from cs_document where case_id = :c").param("c", c.getId()).query(String.class).list();
        assertFalse(keys.isEmpty(), "the case has documents");
        keys.forEach(k -> assertTrue(k.startsWith("cases/" + c.getId() + "/"), "key " + k));
        keys.forEach(k -> assertFalse(k.contains(c.getIdValue()) || k.contains(c.getApplicationId()), "no identifier in the key"));
        keys.forEach(k -> assertDoesNotThrow(() -> store.get(k).close(), "the object exists at its final key"));
        assertEquals(0, jdbc.sql("select count(*) from cs_document where case_id = :c and object_key like 'staged/%'").param("c", c.getId()).query(Integer.class).single());
    }

    // ---- BRD gap fixes (2026-12-18) -------------------------------------------------------------------------------------

    @Test @Order(96)
    void supervisorsDistrictReferralComesBackToTheSupervisor() {
        CaseEntity c = newCase(); Actor lo = ownerOf(c);
        c = act(c, lo, "ESCALATE", "unsure", Map.of("escalationReason", "MATTER_REQUIRING_HIGHER_LEVEL_APPROVAL"), null);
        c = act(c, SUP, "FORWARD_DISTRICT", null, Map.of("unitCode", "DISTRICT_1"), null);
        assertEquals("DISTRICT_REVIEW", c.getStatus());
        String app = c.getApplicationId();
        assertTrue(inQueue(SUP, "DISTRICT_REFERRED", app), "the supervisor sees what they sent to the district");
        assertTrue(inQueue(lo, "DISTRICT_REFERRED", app), "and so does the owning Legal Officer");
        c = act(c, DO_A, "SUBMIT_TO_LEGAL", "verified", Map.of(), docsFor("DISTRICT"));
        assertEquals("DISTRICT_REVIEW_COMPLETED", c.getStatus());
        assertEquals("sup-1", c.getAssignedToId(), "back to the supervisor who sent it");
        assertTrue(inQueue(SUP, "ESCALATED", app), "the returned case is in the supervisor's work list");
        assertEquals(lo.id(), c.getOwnerId(), "the owner does not change");
        // the supervisor can now act on it
        c = act(c, SUP, "ISSUE_NOTICE", null, Map.of(), null);
        assertEquals("NOTICE_ISSUED", c.getStatus());
        assertEquals(lo.id(), c.getAssignedToId(), "a supervisor's notice goes to the owning Legal Officer, as before");
    }

    @Test @Order(95)
    void adminReassignmentMovesTheOwnerAndTheDistrictReturnFollows() {
        CaseEntity c = newCase(); Actor first = ownerOf(c);
        Actor second = first.id().equals("lo-1") ? LO2 : LO1;
        c = act(c, ADMIN, "ADMIN_REASSIGN", "first is on leave", Map.of("assigneeId", second.id()), null);
        assertEquals(second.id(), c.getAssignedToId());
        assertEquals(second.id(), c.getOwnerId(), "the owner follows the reassignment");
        c = act(c, second, "FORWARD_DISTRICT", null, Map.of("unitCode", "DISTRICT_1"), null);
        c = act(c, DO_A, "SUBMIT_TO_LEGAL", "verified", Map.of(), docsFor("DISTRICT"));
        assertEquals(second.id(), c.getAssignedToId(), "returns to the officer who sent it, not the first owner");
    }

    @Test @Order(94)
    void aLeaverIsNotGivenTheCaseBack() {
        CaseEntity c = newCase(); Actor lo = ownerOf(c);
        c = act(c, lo, "FORWARD_DISTRICT", null, Map.of("unitCode", "DISTRICT_1"), null);
        OFF.add(lo.id());
        try {
            c = act(c, DO_A, "SUBMIT_TO_LEGAL", "verified", Map.of(), docsFor("DISTRICT"));
            assertNotNull(c.getAssignedToId());
            assertNotEquals(lo.id(), c.getAssignedToId(), "an inactive officer must not receive it");
            assertEquals(c.getAssignedToId(), c.getOwnerId(), "the new officer becomes the owner");
        } finally { OFF.remove(lo.id()); }
    }

    @Test @Order(93)
    void withNoActiveLegalOfficerTheSubmissionIsKeptUnassignedAndPickedUpLater() {
        OFF.addAll(Set.of("lo-1", "lo-2"));
        CaseEntity c;
        try {
            c = newCase();
            assertNotNull(c.getApplicationId(), "the application is saved");
            assertNull(c.getAssignedToId(), "and waits for an officer");
            assertEquals("LEGAL_OFFICER", c.getAssignedToRole());
            assertEquals(0, unassignedCases.assignWaitingCases(), "still nobody active");
        } finally { OFF.removeAll(Set.of("lo-1", "lo-2")); }
        assertTrue(unassignedCases.assignWaitingCases() >= 1);
        c = reload(c);
        assertNotNull(c.getAssignedToId());
        assertEquals(c.getAssignedToId(), c.getOwnerId());
        assertEquals(1, jdbc.sql("SELECT count(*) FROM cs_case_event WHERE case_id=:id AND action='AUTO_ASSIGN'").param("id", c.getId()).query(Long.class).single());
        c = act(c, ownerOf(c), "ISSUE_NOTICE", null, Map.of(), null);      // and the officer can work on it
        assertEquals("NOTICE_ISSUED", c.getStatus());
    }

    @Test @Order(92)
    void escalatingWithNoActiveSupervisorKeepsTheCaseWaitingForOne() {
        CaseEntity c = newCase(); Actor lo = ownerOf(c);
        OFF.add("sup-1");
        try {
            c = act(c, lo, "ESCALATE", "unsure", Map.of("escalationReason", "MATTER_REQUIRING_HIGHER_LEVEL_APPROVAL"), null);
            assertEquals("ESCALATED", c.getStatus());
            assertNull(c.getAssignedToId());
            assertEquals("LEGAL_SUPERVISOR", c.getAssignedToRole());
        } finally { OFF.remove("sup-1"); }
        assertTrue(unassignedCases.assignWaitingCases() >= 1);
        assertEquals("sup-1", reload(c).getAssignedToId());
    }

    @Test @Order(91)
    void clearingACaseEndsTheStopListInTheIdSystem() {
        CaseEntity c = newCase(); Actor lo = ownerOf(c);
        c = act(c, lo, "REJECT", "no grounds", Map.of("rejectionReason", firstCode("REJECTION_REASON")), null);
        assertEquals("CLEARED", c.getStatus());
        assertEquals(1, jdbc.sql("SELECT count(*) FROM cs_outbox WHERE case_id=:id AND payload->>'hook'='CLEAR_STOPLIST'").param("id", c.getId()).query(Long.class).single());
        while (outbox.deliverBatch() > 0) { /* drain */ }
        assertTrue(SENT.contains("CLEARSTOP:" + c.getApplicationId()));
    }

    @Test @Order(90)
    void theCreatorsNameIsStoredNextToTheUserId() {
        CaseEntity c = newCase();
        assertEquals("Submitter", jdbc.sql("SELECT created_by_name FROM cs_case WHERE id=:id").param("id", c.getId()).query(String.class).single());
    }
}
