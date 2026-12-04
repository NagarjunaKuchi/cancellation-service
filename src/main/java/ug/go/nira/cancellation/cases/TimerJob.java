package ug.go.nira.cancellation.cases;

import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.workflow.*;

/**
 * Fires the onExpiry system action of any open stage whose timer has elapsed, and keeps event partitions ahead.
 * A PostgreSQL advisory lock makes this safe with several pods; each case is processed in its own transaction.
 */
@Component
public class TimerJob {
    private static final Logger log = LoggerFactory.getLogger(TimerJob.class);
    private static final long LOCK_KEY = 7_201_001L;
    private record Due(UUID caseId, String stageCode, int workflowVersion) {}

    private final JdbcClient jdbc; private final ActionEngine engine; private final WorkflowRegistry registry; private final MeterRegistry metrics;
    private final TransactionTemplate outer; private final TransactionTemplate perCase;
    public TimerJob(JdbcClient jdbc, ActionEngine engine, WorkflowRegistry registry, MeterRegistry metrics, PlatformTransactionManager tm) {
        this.jdbc = jdbc; this.engine = engine; this.registry = registry; this.metrics = metrics;
        this.outer = new TransactionTemplate(tm);
        this.perCase = new TransactionTemplate(tm);
        this.perCase.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Scheduled(cron = "${cancellation.timers.cron:0 */5 * * * *}")
    public void run() { runOnce(); }

    /** Returns the number of timers fired. Public for tests. */
    public int runOnce() {
        Integer n = outer.execute(st -> doRun());
        return n == null ? 0 : n;
    }

    /** Runs inside a transaction that holds a transaction-scoped advisory lock, so only one pod fires timers at a time. */
    private int doRun() {
        Boolean got = jdbc.sql("SELECT pg_try_advisory_xact_lock(:k)").param("k", LOCK_KEY).query(Boolean.class).single();
        if (!Boolean.TRUE.equals(got)) return 0;
        {
            int fired = 0;
            List<Due> due = jdbc.sql("""
                    SELECT s.case_id, s.stage_code, c.workflow_version FROM cs_stage_record s JOIN cs_case c ON c.id = s.case_id
                     WHERE s.state='OPEN' AND s.due_at IS NOT NULL AND s.due_at <= now() AND c.closed_at IS NULL ORDER BY s.due_at LIMIT 200
                    """).query((rs, i) -> new Due(rs.getObject(1, UUID.class), rs.getString(2), rs.getInt(3))).list();
            for (Due d : due) {
                var st = registry.get(d.workflowVersion()).def().stage(d.stageCode());
                if (st == null || st.timer() == null) continue;
                try {
                    perCase.executeWithoutResult(t -> engine.execute(d.caseId(), st.timer().onExpiry(), null, Actor.SYSTEM, new ActionEngine.ActionRequest(null, null, null)));
                    fired++;
                    metrics.counter("cancellation.timer.fired", "stage", d.stageCode()).increment();
                } catch (RuntimeException e) {
                    log.error("Timer action {} failed for case {}: {}", st.timer().onExpiry(), d.caseId(), e.getMessage());
                    metrics.counter("cancellation.timer.failed", "stage", d.stageCode()).increment();
                }
            }
            jdbc.sql("SELECT cs_ensure_event_partitions(12)").query(Integer.class).single();
            return fired;
        }
    }
}
