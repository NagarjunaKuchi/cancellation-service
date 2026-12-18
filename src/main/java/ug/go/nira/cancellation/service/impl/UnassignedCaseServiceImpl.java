package ug.go.nira.cancellation.service.impl;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import ug.go.nira.cancellation.common.Json;
import ug.go.nira.cancellation.repository.CaseRepository;
import ug.go.nira.cancellation.repository.MaintenanceRepository;
import ug.go.nira.cancellation.security.Actor;
import ug.go.nira.cancellation.service.AssignmentService;
import ug.go.nira.cancellation.service.CaseHistoryService;
import ug.go.nira.cancellation.service.UnassignedCaseService;
import ug.go.nira.cancellation.service.WorkflowService;

/** Same pattern as the timers: an advisory lock keeps pods apart and each case is handled in its own transaction. */
@Service
class UnassignedCaseServiceImpl implements UnassignedCaseService {
    private static final Logger log = LoggerFactory.getLogger(UnassignedCaseServiceImpl.class);
    private static final long LOCK_KEY = 7_201_002L;
    private static final int BATCH = 100;

    private final CaseRepository cases;
    private final MaintenanceRepository maintenance;
    private final WorkflowService workflows;
    private final AssignmentService assignments;
    private final CaseHistoryService history;
    private final Clock clock;
    private final TransactionTemplate outer;
    private final TransactionTemplate perCase;

    UnassignedCaseServiceImpl(CaseRepository cases, MaintenanceRepository maintenance, WorkflowService workflows, AssignmentService assignments,
                              CaseHistoryService history, Clock clock, PlatformTransactionManager tm) {
        this.cases = cases; this.maintenance = maintenance; this.workflows = workflows; this.assignments = assignments; this.history = history; this.clock = clock;
        this.outer = new TransactionTemplate(tm);
        this.perCase = new TransactionTemplate(tm);
        this.perCase.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public int assignWaitingCases() {
        Integer n = outer.execute(st -> run());
        return n == null ? 0 : n;
    }

    private int run() {
        if (!maintenance.tryAdvisoryTransactionLock(LOCK_KEY)) return 0;
        int done = 0;
        for (UUID id : cases.findWaitingForAssignment(PageRequest.of(0, BATCH))) {
            try {
                Boolean ok = perCase.execute(st -> assign(id));
                if (Boolean.TRUE.equals(ok)) done++;
            } catch (RuntimeException e) {
                log.warn("Could not assign waiting case {}: {}", id, e.toString());
            }
        }
        return done;
    }

    private boolean assign(UUID id) {
        var c = cases.lockById(id).orElse(null);
        if (c == null || c.getAssignedToId() != null || c.getAssignedToRole() == null || c.getClosedAt() != null) return false;
        var wf = workflows.get(c.getWorkflowVersion()).def();
        if (wf.roles().get(c.getAssignedToRole()) == null) return false;
        String unit = "DISTRICT_OFFICER".equals(c.getAssignedToRole()) ? String.valueOf(Json.readMap(c.getAttrs()).get("district")) : null;
        if ("null".equals(unit)) unit = null;
        var who = assignments.pick(wf, c.getAssignedToRole(), unit, null);
        if (who.id() == null) return false;                 // still nobody active
        OffsetDateTime now = OffsetDateTime.now(clock);
        c.setAssignedToId(who.id()); c.setAssignedToName(who.name()); c.setAssignedAt(now);
        if (AssignmentService.OWNER_ROLE.equals(who.role())) { c.setOwnerId(who.id()); c.setOwnerName(who.name()); c.setOwnerRole(who.role()); }
        c.setUpdatedAt(now);
        cases.saveAndFlush(c);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("assignedTo", who.id());
        history.record(c.getId(), history.nextSequence(c.getId()), "AUTO_ASSIGN", c.getStatus(), c.getStatus(), Actor.SYSTEM, null, details, now);
        return true;
    }
}
