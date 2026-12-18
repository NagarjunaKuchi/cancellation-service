package ug.go.nira.cancellation.scheduler;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ug.go.nira.cancellation.service.OutboxService;
import ug.go.nira.cancellation.service.TimerService;
import ug.go.nira.cancellation.service.UnassignedCaseService;

/** Triggers only; the work is in the services. */
@Component
@RequiredArgsConstructor
class Schedulers {
    private final OutboxService outbox;
    private final TimerService timers;
    private final UnassignedCaseService unassigned;

    @Scheduled(fixedDelayString = "${cancellation.outbox.poll-millis:5000}")
    void deliverOutbox() { while (outbox.deliverBatch() > 0) { /* drain */ } }

    @Scheduled(cron = "${cancellation.timers.cron:0 */5 * * * *}")
    void fireTimers() { timers.fireDueTimers(); }

    @Scheduled(fixedDelayString = "${cancellation.assignment.pickup-millis:60000}", initialDelayString = "${cancellation.assignment.pickup-millis:60000}")
    void assignWaitingCases() { unassigned.assignWaitingCases(); }
}
