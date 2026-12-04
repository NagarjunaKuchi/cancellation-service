package ug.go.nira.cancellation.integration;

import io.micrometer.core.instrument.MeterRegistry;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import ug.go.nira.cancellation.cases.ActionEngine;
import ug.go.nira.cancellation.security.CancellationProperties;

/**
 * Delivers outbox rows (ID-system calls and notifications) after the case transaction committed.
 * At-least-once: handlers must be idempotent. Rows are claimed with FOR UPDATE SKIP LOCKED so several pods can run it.
 */
@Component
public class OutboxDispatcher {
    private static final Logger log = LoggerFactory.getLogger(OutboxDispatcher.class);
    private record Row(long id, java.util.UUID caseId, String kind, String payload, int attempts) {}

    private final JdbcClient jdbc; private final TransactionTemplate tx; private final Gateways.IdLifecycle lifecycle;
    private final Gateways.Notifier notifier; private final CancellationProperties props; private final MeterRegistry metrics;

    public OutboxDispatcher(JdbcClient jdbc, TransactionTemplate tx, Gateways.IdLifecycle lifecycle, Gateways.Notifier notifier,
                            CancellationProperties props, MeterRegistry metrics) {
        this.jdbc = jdbc; this.tx = tx; this.lifecycle = lifecycle; this.notifier = notifier; this.props = props; this.metrics = metrics;
        metrics.gauge("cancellation.outbox.dead", this, d -> d.count("DEAD"));
        metrics.gauge("cancellation.outbox.pending", this, d -> d.count("PENDING") + d.count("FAILED"));
    }

    long count(String state) { return jdbc.sql("SELECT count(*) FROM cs_outbox WHERE state=:s").param("s", state).query(Long.class).single(); }

    @Scheduled(fixedDelayString = "${cancellation.outbox.poll-millis:5000}")
    public void poll() { while (runOnce() > 0) { /* drain */ } }

    /** Processes one batch; returns rows handled. Public for tests. */
    public int runOnce() {
        Integer n = tx.execute(s -> {
            List<Row> rows = jdbc.sql("""
                    SELECT id, case_id, kind, payload::text, attempts FROM cs_outbox
                     WHERE state IN ('PENDING','FAILED') AND next_attempt_at <= now()
                     ORDER BY id LIMIT 20 FOR UPDATE SKIP LOCKED
                    """).query((rs, i) -> new Row(rs.getLong(1), rs.getObject(2, java.util.UUID.class), rs.getString(3), rs.getString(4), rs.getInt(5))).list();
            for (Row r : rows) {
                try {
                    handle(r);
                    jdbc.sql("UPDATE cs_outbox SET state='SENT', sent_at=now(), attempts=attempts+1, last_error=NULL WHERE id=:id").param("id", r.id()).update();
                    metrics.counter("cancellation.outbox.sent", "kind", r.kind()).increment();
                } catch (RuntimeException e) {
                    int attempts = r.attempts() + 1;
                    boolean dead = attempts >= props.outbox().maxAttempts();
                    long delaySec = Math.min(30L * (1L << Math.min(attempts, 10)), 3600L);
                    jdbc.sql("UPDATE cs_outbox SET state=:st, attempts=:a, last_error=:e, next_attempt_at=now() + make_interval(secs => :d) WHERE id=:id")
                            .param("st", dead ? "DEAD" : "FAILED").param("a", attempts).param("e", String.valueOf(e.getMessage()).substring(0, Math.min(500, String.valueOf(e.getMessage()).length())))
                            .param("d", (double) delaySec).param("id", r.id()).update();
                    log.warn("Outbox row {} ({}) failed attempt {}{}", r.id(), r.kind(), attempts, dead ? " - marked DEAD" : "");
                    metrics.counter("cancellation.outbox.failed", "kind", r.kind()).increment();
                }
            }
            return rows.size();
        });
        return n == null ? 0 : n;
    }

    private record CaseInfo(String idType, String idValue, String email, String cc, String phone) {}

    private void handle(Row r) {
        Map<String, Object> p = ActionEngine.readMap(r.payload());
        CaseInfo c = jdbc.sql("SELECT id_type, id_value, contact_email, contact_country_code, contact_phone FROM cs_case WHERE id=:id").param("id", r.caseId())
                .query((rs, i) -> new CaseInfo(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5))).single();
        String app = String.valueOf(p.get("applicationId"));
        if ("HOOK".equals(r.kind())) {
            switch (String.valueOf(p.get("hook"))) {
                case "SET_STOPLISTED" -> lifecycle.setStopListed(c.idType(), c.idValue(), app);
                case "DEACTIVATE_ID" -> lifecycle.deactivate(c.idType(), c.idValue(), app);
                case "REACTIVATE_ID" -> lifecycle.reactivate(c.idType(), c.idValue(), app);
                case "SEND_STATUS_MA" -> lifecycle.sendStatus(c.idType(), c.idValue(), app, String.valueOf(p.get("status")));
                default -> throw new IllegalStateException("Unknown hook " + p.get("hook"));
            }
        } else if ("NOTIFY".equals(r.kind())) {
            String event = String.valueOf(p.get("event"));
            sendTemplate(event, "EMAIL", c.email(), app);
            sendTemplate(event, "SMS", c.phone() == null ? null : (c.cc() == null ? "" : c.cc()) + c.phone(), app);
        } else throw new IllegalStateException("Unknown outbox kind " + r.kind());
    }

    @SuppressWarnings("unchecked")
    private void sendTemplate(String event, String channel, String recipient, String app) {
        if (recipient == null || recipient.isBlank()) return;
        var meta = jdbc.sql("SELECT meta::text FROM cs_ref_data WHERE type='NOTIFICATION_TEMPLATE' AND code=:c AND active").param("c", event + "|" + channel).query(String.class).optional();
        if (meta.isEmpty()) return;
        Map<String, Object> m = ActionEngine.readMap(meta.get());
        String body = String.valueOf(m.getOrDefault("body", ""));
        if (body.startsWith("[No notification")) return;     // template says: no external notification for this event
        String subject = String.valueOf(m.getOrDefault("subject", ""));
        body = body.replace("[Reference Number]", app).replace("[Name]", "Applicant");
        notifier.send(channel, recipient, subject.replace("[Reference Number]", app), body);
    }
}
