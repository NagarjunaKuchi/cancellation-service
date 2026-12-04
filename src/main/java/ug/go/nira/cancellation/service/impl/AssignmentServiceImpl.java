package ug.go.nira.cancellation.service.impl;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import ug.go.nira.cancellation.common.ApiException;
import ug.go.nira.cancellation.domain.AssignmentCursorEntity;
import ug.go.nira.cancellation.domain.CaseEntity;
import ug.go.nira.cancellation.integration.UserDirectory;
import ug.go.nira.cancellation.repository.AssignmentCursorRepository;
import ug.go.nira.cancellation.service.AssignmentService;
import ug.go.nira.cancellation.workflow.WorkflowDef;

/**
 * Round-robin position is kept in cs_assignment_cursor under a row lock, so all pods agree.
 * Must run inside the caller's transaction: the lock is held until it commits.
 */
@Service
@RequiredArgsConstructor
class AssignmentServiceImpl implements AssignmentService {
    private final UserDirectory directory;
    private final AssignmentCursorRepository cursors;
    private final Clock clock;

    @Override
    public Assigned resolve(WorkflowDef wf, WorkflowDef.Assignee rule, CaseEntity c, String reporterId, Map<String, Object> data) {
        if (rule == null || "KEEP".equals(rule.strategy())) return null;
        if ("LEGAL_OWNER".equals(rule.strategy())) {
            if (c == null || c.getOwnerId() == null) throw new ApiException(HttpStatus.CONFLICT, "NO_OWNER", "The case has no recorded owning Legal Officer");
            return new Assigned(c.getOwnerId(), c.getOwnerName(), c.getOwnerRole() == null ? OWNER_ROLE : c.getOwnerRole());
        }
        var role = wf.roles().get(rule.role());
        String unit = rule.unitFrom() != null && data != null && data.get(rule.unitFrom()) != null ? data.get(rule.unitFrom()).toString() : null;
        List<UserDirectory.DirUser> pool = new ArrayList<>(directory.usersInRole(role.keycloakRole(), unit));
        if (rule.excludeReporter() && reporterId != null) pool.removeIf(u -> u.id().equals(reporterId));
        if (pool.isEmpty()) throw new ApiException(HttpStatus.CONFLICT, "NO_ASSIGNEE_AVAILABLE",
                "No user available in role " + role.label() + (unit == null ? "" : " for unit " + unit));

        String key = rule.role() + ":" + (unit == null ? "*" : unit);
        cursors.createIfAbsent(key);
        AssignmentCursorEntity cursor = cursors.lockByKey(key).orElseThrow();
        String last = cursor.getLastUserId();
        UserDirectory.DirUser next = pool.stream().filter(u -> last == null || u.id().compareTo(last) > 0).findFirst().orElse(pool.get(0));
        cursor.setLastUserId(next.id());
        cursor.setUpdatedAt(OffsetDateTime.now(clock));
        return new Assigned(next.id(), next.name(), rule.role());
    }
}
