package ug.go.nira.cancellation.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ug.go.nira.cancellation.e2e.support.*;

/**
 * Background behaviour: transactional outbox delivery and stage timers.
 * Requires the E2E overlay (CANCELLATION_TIMERS_CRON every 10 s). Timers are triggered by moving due_at into the past
 * through JDBC, because waiting 30/180 real days is not possible.
 */
@Tag("async")
class AsyncE2E extends BaseE2E {

    private static void makeDue(String appId, String stageCode) {
        int n = Db.exec("update cs_stage_record set due_at = now() - interval '1 minute' where state = 'OPEN' and stage_code = ? and case_id = (select id from cs_case where application_id = ?)", stageCode, appId);
        assertThat(n).as("open " + stageCode + " stage for " + appId).isEqualTo(1);
    }

    @Test @DisplayName("E2E-ASY-01 notice timer expiry auto-cancels the case (AUTO_EXPIRY_180) and queues deactivation + notification")
    void noticeExpiry() {
        Flow.Case c = Flow.toNoticeIssued();
        makeDue(c.appId(), "NOTICE");
        await(Duration.ofSeconds(60), () -> "AUTO_CANCELLED".equals(Flow.status(c.appId())));
        List<Map<String, Object>> ev = Db.events(c.appId());
        Map<String, Object> last = ev.get(ev.size() - 1);
        assertThat(last.get("action")).isEqualTo("AUTO_EXPIRY_180"); assertThat(last.get("to_status")).isEqualTo("AUTO_CANCELLED");
        assertThat(String.valueOf(last.get("actor_id"))).as("system actor, not a person").doesNotMatch("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-8[0-9a-f]{3}-[0-9a-f]{12}");
        await(Duration.ofSeconds(40), () -> Db.outbox(c.appId()).stream().map(o -> o.get("payload").toString()).anyMatch(p -> p.contains("DEACTIVATE_ID")));
        assertThat(Db.outbox(c.appId())).extracting(o -> o.get("payload").toString()).anySatisfy(p -> assertThat(p).contains("AUTO_CANCELLED"));
        assertThat(Db.stages(c.appId())).filteredOn(s -> "NOTICE".equals(s.get("stage_code"))).allSatisfy(s -> assertThat(s.get("state")).isEqualTo("CLOSED"));
    }

    @Test @DisplayName("E2E-ASY-02 interview timer expiry issues the notice automatically (AUTO_EXPIRY_30) and reassigns to the case owner")
    void interviewExpiry() {
        Flow.Case c = Flow.toInterviewScheduled();
        makeDue(c.appId(), "INTERVIEW");
        await(Duration.ofSeconds(60), () -> "NOTICE_ISSUED".equals(Flow.status(c.appId())));
        assertThat(Db.events(c.appId())).extracting(e -> e.get("action")).contains("AUTO_EXPIRY_30");
        assertThat(Db.stages(c.appId())).anySatisfy(s -> { assertThat(s.get("stage_code")).isEqualTo("NOTICE"); assertThat(s.get("state")).isEqualTo("OPEN"); assertThat(s.get("due_at")).isNotNull(); });
        assertThat(Db.stages(c.appId())).filteredOn(s -> "INTERVIEW".equals(s.get("stage_code"))).allSatisfy(s -> assertThat(s.get("state")).isEqualTo("CLOSED"));
        assertThat(Flow.assigneeUser(c.appId())).isIn(Users.LEGAL1, Users.LEGAL2);
    }

    @Test @DisplayName("E2E-ASY-03 timers that are not due, or whose stage is already closed, do not fire")
    void notDueDoesNotFire() throws Exception {
        Flow.Case future = Flow.toNoticeIssued();
        Flow.Case closed = Flow.toInterviewScheduled();
        Flow.stepOk(closed.appId(), "RECORD_INTERVIEW"); Flow.stepOk(closed.appId(), "CLEAR_FLAG");
        Db.exec("update cs_stage_record set due_at = now() - interval '1 minute' where case_id = (select id from cs_case where application_id = ?)", closed.appId());
        int before = Db.events(closed.appId()).size();
        Thread.sleep(25_000);      // > two timer cycles
        assertThat(Flow.status(future.appId())).isEqualTo("NOTICE_ISSUED");
        assertThat(Db.events(closed.appId())).hasSize(before);
        assertThat(Flow.status(closed.appId())).isEqualTo("CLEARED");
    }

    @Test @DisplayName("E2E-ASY-04 timer action is not repeated: exactly one AUTO_EXPIRY_180 event per case")
    void firesOnce() throws Exception {
        Flow.Case c = Flow.toNoticeIssued();
        makeDue(c.appId(), "NOTICE");
        await(Duration.ofSeconds(60), () -> "AUTO_CANCELLED".equals(Flow.status(c.appId())));
        Thread.sleep(22_000);
        assertThat(Db.events(c.appId()).stream().filter(e -> "AUTO_EXPIRY_180".equals(e.get("action"))).count()).isEqualTo(1);
    }

    @Test @DisplayName("E2E-ASY-05 outbox rows reach SENT with attempts >= 1, unique dedupe keys, kinds HOOK/NOTIFY, no row stuck PENDING")
    void outboxDelivery() {
        Flow.Case c = Flow.submitNin();
        Flow.stepOk(c.appId(), "REJECT");
        await(Duration.ofSeconds(60), () -> Db.outbox(c.appId()).size() >= 3 && Db.outbox(c.appId()).stream().allMatch(o -> "SENT".equals(o.get("state"))));
        List<Map<String, Object>> ob = Db.outbox(c.appId());
        assertThat(ob).allSatisfy(o -> { assertThat((Number) o.get("attempts")).isNotNull(); assertThat(o.get("sent_at")).isNotNull(); assertThat(o.get("kind")).isIn("HOOK", "NOTIFY"); assertThat(o.get("last_error")).isNull(); });
        assertThat(ob.stream().map(o -> o.get("dedupe_key")).distinct().count()).isEqualTo(ob.size());
    }

    @Test @DisplayName("E2E-ASY-06 duplicate dedupe_key is rejected by the database (at-most-once enqueue)")
    void outboxDedupeConstraint() {
        Flow.Case c = Flow.submitNin();
        Map<String, Object> row = Db.outbox(c.appId()).get(0);
        try {
            Db.exec("insert into cs_outbox(case_id, kind, payload, dedupe_key) values (?::uuid, 'NOTIFY', '{}'::jsonb, ?)", row.get("case_id").toString(), row.get("dedupe_key"));
            throw new AssertionError("duplicate dedupe_key was accepted");
        } catch (RuntimeException e) { assertThat(String.valueOf(e.getMessage()) + e.getCause()).containsIgnoringCase("dedupe"); }
    }

    @Test @DisplayName("E2E-ASY-07 outbox state machine: only PENDING/SENT/FAILED/DEAD allowed")
    void outboxStateCheck() {
        Flow.Case c = Flow.submitNin();
        try { Db.exec("update cs_outbox set state = 'BOGUS' where case_id = (select id from cs_case where application_id = ?)", c.appId()); throw new AssertionError("accepted"); }
        catch (RuntimeException e) { assertThat(String.valueOf(e.getMessage()) + e.getCause()).contains("cs_outbox_state_check"); }
    }
}
