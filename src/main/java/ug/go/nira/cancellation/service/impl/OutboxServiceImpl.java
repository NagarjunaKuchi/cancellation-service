package ug.go.nira.cancellation.service.impl;

import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ug.go.nira.cancellation.common.Json;
import ug.go.nira.cancellation.domain.CaseEntity;
import ug.go.nira.cancellation.domain.OutboxEntity;
import ug.go.nira.cancellation.integration.Gateways;
import ug.go.nira.cancellation.repository.CaseRepository;
import ug.go.nira.cancellation.repository.OutboxRepository;
import ug.go.nira.cancellation.security.CancellationProperties;
import ug.go.nira.cancellation.service.OutboxService;
import ug.go.nira.cancellation.service.ReferenceDataService;

/**
 * Delivers outbox rows (ID-system calls and notifications) after the case transaction committed.
 * At-least-once: handlers must be idempotent. Rows are claimed with FOR UPDATE SKIP LOCKED so several pods can run it.
 */
@Service
class OutboxServiceImpl implements OutboxService {
    private static final Logger log = LoggerFactory.getLogger(OutboxServiceImpl.class);
    private static final int BATCH = 20;

    private final OutboxRepository outbox;
    private final CaseRepository cases;
    private final ReferenceDataService refs;
    private final Gateways.IdLifecycle lifecycle;
    private final Gateways.Notifier notifier;
    private final CancellationProperties props;
    private final MeterRegistry metrics;
    private final Clock clock;

    OutboxServiceImpl(OutboxRepository outbox, CaseRepository cases, ReferenceDataService refs, Gateways.IdLifecycle lifecycle,
                      Gateways.Notifier notifier, CancellationProperties props, MeterRegistry metrics, Clock clock) {
        this.outbox = outbox; this.cases = cases; this.refs = refs; this.lifecycle = lifecycle; this.notifier = notifier;
        this.props = props; this.metrics = metrics; this.clock = clock;
        metrics.gauge("cancellation.outbox.dead", this, s -> s.outbox.countByState(OutboxEntity.DEAD));
        metrics.gauge("cancellation.outbox.pending", this, s -> s.outbox.countByState(OutboxEntity.PENDING) + s.outbox.countByState(OutboxEntity.FAILED));
    }

    @Override
    @Transactional
    public void enqueue(UUID caseId, String kind, Map<String, Object> payload, String dedupeKey) {
        outbox.enqueue(caseId, kind, Json.write(payload), dedupeKey);
    }

    @Override
    @Transactional
    public int deliverBatch() {
        List<OutboxEntity> rows = outbox.claimDue(BATCH);
        for (OutboxEntity r : rows) {
            try {
                handle(r);
                r.setState(OutboxEntity.SENT);
                r.setSentAt(OffsetDateTime.now(clock));
                r.setAttempts(r.getAttempts() + 1);
                r.setLastError(null);
                metrics.counter("cancellation.outbox.sent", "kind", r.getKind()).increment();
            } catch (RuntimeException e) {
                int attempts = r.getAttempts() + 1;
                boolean dead = attempts >= props.outbox().maxAttempts();
                long delaySeconds = Math.min(30L * (1L << Math.min(attempts, 10)), 3600L);
                String msg = String.valueOf(e.getMessage());
                r.setState(dead ? OutboxEntity.DEAD : OutboxEntity.FAILED);
                r.setAttempts(attempts);
                r.setLastError(msg.substring(0, Math.min(500, msg.length())));
                r.setNextAttemptAt(OffsetDateTime.now(clock).plusSeconds(delaySeconds));
                log.warn("Outbox row {} ({}) failed attempt {}{}", r.getId(), r.getKind(), attempts, dead ? " - marked DEAD" : "");
                metrics.counter("cancellation.outbox.failed", "kind", r.getKind()).increment();
            }
        }
        return rows.size();
    }

    private void handle(OutboxEntity r) {
        Map<String, Object> p = Json.readMap(r.getPayload());
        CaseEntity c = cases.findById(r.getCaseId()).orElseThrow(() -> new IllegalStateException("Case " + r.getCaseId() + " not found"));
        String app = String.valueOf(p.get("applicationId"));
        switch (r.getKind()) {
            case "HOOK" -> {
                switch (String.valueOf(p.get("hook"))) {
                    case "SET_STOPLISTED" -> lifecycle.setStopListed(c.getIdType(), c.getIdValue(), app);
                    case "DEACTIVATE_ID" -> lifecycle.deactivate(c.getIdType(), c.getIdValue(), app);
                    case "REACTIVATE_ID" -> lifecycle.reactivate(c.getIdType(), c.getIdValue(), app);
                    case "CLEAR_STOPLIST" -> lifecycle.clearStopList(c.getIdType(), c.getIdValue(), app);
                    case "SEND_STATUS_MA" -> lifecycle.sendStatus(c.getIdType(), c.getIdValue(), app, String.valueOf(p.get("status")));
                    default -> throw new IllegalStateException("Unknown hook " + p.get("hook"));
                }
            }
            case "NOTIFY" -> {
                String event = String.valueOf(p.get("event"));
                send(event, "EMAIL", c.getContactEmail(), app);
                send(event, "SMS", c.getContactPhone() == null ? null : (c.getContactCountryCode() == null ? "" : c.getContactCountryCode()) + c.getContactPhone(), app);
            }
            default -> throw new IllegalStateException("Unknown outbox kind " + r.getKind());
        }
    }

    private void send(String event, String channel, String recipient, String app) {
        if (recipient == null || recipient.isBlank()) return;
        var template = refs.template(event, channel);
        if (template.isEmpty()) return;
        Map<String, Object> m = template.get();
        String body = String.valueOf(m.getOrDefault("body", ""));
        if (body.startsWith("[No notification")) return;     // the template says: no external notification for this event
        String subject = String.valueOf(m.getOrDefault("subject", ""));
        notifier.send(channel, recipient, subject.replace("[Reference Number]", app),
                body.replace("[Reference Number]", app).replace("[Name]", "Applicant"));
    }
}
