package ug.go.nira.cancellation.service.impl;

import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import ug.go.nira.cancellation.repository.MaintenanceRepository;
import ug.go.nira.cancellation.repository.StageRecordRepository;
import ug.go.nira.cancellation.service.ActionService;
import ug.go.nira.cancellation.service.TimerService;
import ug.go.nira.cancellation.service.WorkflowService;

/**
 * Fires the onExpiry system action of any open stage whose timer has elapsed, and keeps event partitions ahead.
 * A transaction-scoped PostgreSQL advisory lock makes this safe with several pods; each case runs in its own transaction.
 */
@Service
class TimerServiceImpl implements TimerService {
    private static final Logger log = LoggerFactory.getLogger(TimerServiceImpl.class);
    private static final long LOCK_KEY = 7_201_001L;
    private static final int BATCH = 200;

    private final StageRecordRepository stages;
    private final MaintenanceRepository maintenance;
    private final WorkflowService workflows;
    private final ActionService actions;
    private final MeterRegistry metrics;
    private final Clock clock;
    private final TransactionTemplate outer;
    private final TransactionTemplate perCase;

    TimerServiceImpl(StageRecordRepository stages, MaintenanceRepository maintenance, WorkflowService workflows, ActionService actions,
                     MeterRegistry metrics, Clock clock, PlatformTransactionManager tm) {
        this.stages = stages; this.maintenance = maintenance; this.workflows = workflows; this.actions = actions; this.metrics = metrics; this.clock = clock;
        this.outer = new TransactionTemplate(tm);
        this.perCase = new TransactionTemplate(tm);
        this.perCase.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public int fireDueTimers() {
        Integer n = outer.execute(st -> doRun());
        return n == null ? 0 : n;
    }

    private int doRun() {
        if (!maintenance.tryAdvisoryTransactionLock(LOCK_KEY)) return 0;
        int fired = 0;
        List<StageRecordRepository.DueTimer> due = stages.findDue(OffsetDateTime.now(clock), PageRequest.of(0, BATCH));
        for (var d : due) {
            var stage = workflows.get(d.workflowVersion()).def().stage(d.stageCode());
            if (stage == null || stage.timer() == null) continue;
            try {
                perCase.executeWithoutResult(t -> actions.executeSystem(d.caseId(), stage.timer().onExpiry()));
                fired++;
                metrics.counter("cancellation.timer.fired", "stage", d.stageCode()).increment();
            } catch (RuntimeException e) {
                log.error("Timer action {} failed for case {}: {}", stage.timer().onExpiry(), d.caseId(), e.getMessage());
                metrics.counter("cancellation.timer.failed", "stage", d.stageCode()).increment();
            }
        }
        maintenance.ensureEventPartitions(12);
        return fired;
    }
}
