package ug.go.nira.cancellation.service.impl;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import ug.go.nira.cancellation.common.ApiException;
import ug.go.nira.cancellation.common.Json;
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
        if ("LEGAL_OWNER".equals(rule.strategy())) return returnTarget(wf, c);
        String unit = rule.unitFrom() != null && data != null && data.get(rule.unitFrom()) != null ? data.get(rule.unitFrom()).toString() : null;
        return pick(wf, rule.role(), unit, rule.excludeReporter() ? reporterId : null);
    }

    @Override
    public Assigned pick(WorkflowDef wf, String roleCode, String unit, String excludeUserId) {
        var role = wf.roles().get(roleCode);
        List<UserDirectory.DirUser> pool = new ArrayList<>(directory.usersInRole(role.keycloakRole(), unit));
        if (excludeUserId != null) pool.removeIf(u -> u.id().equals(excludeUserId));
        // BRD 7.1 rule 7: with no active officer the case is still saved and stays unassigned (role kept so it can be picked up later).
        if (pool.isEmpty()) return new Assigned(null, null, roleCode);

        String key = roleCode + ":" + (unit == null ? "*" : unit);
        cursors.createIfAbsent(key);
        AssignmentCursorEntity cursor = cursors.lockByKey(key).orElseThrow();
        String last = cursor.getLastUserId();
        UserDirectory.DirUser next = pool.stream().filter(u -> last == null || u.id().compareTo(last) > 0).findFirst().orElse(pool.get(0));
        cursor.setLastUserId(next.id());
        cursor.setUpdatedAt(OffsetDateTime.now(clock));
        return new Assigned(next.id(), next.name(), roleCode);
    }

    /**
     * Where a case goes "back to the Legal Officer": after a district review, the person who sent it to the district (BRD 7.3.4:
     * the officer who initiated the referral); otherwise the case owner. If that person is no longer active in the role, the case
     * goes to the next active officer of that role by round-robin (or stays unassigned when there is none).
     */
    private Assigned returnTarget(WorkflowDef wf, CaseEntity c) {
        if (c == null) throw new ApiException(HttpStatus.CONFLICT, "NO_OWNER", "The case has no recorded owning Legal Officer");
        String id = c.getOwnerId(), name = c.getOwnerName(), role = c.getOwnerRole() == null ? OWNER_ROLE : c.getOwnerRole();
        if (DISTRICT_REVIEW.equals(c.getStatus())) {
            Object ref = Json.readMap(c.getAttrs()).get(REFERRER_ATTR);
            if (ref instanceof Map<?, ?> m && m.get("id") != null) {
                id = String.valueOf(m.get("id"));
                name = m.get("name") == null ? null : String.valueOf(m.get("name"));
                role = m.get("role") == null ? OWNER_ROLE : String.valueOf(m.get("role"));
            }
        }
        if (id == null) throw new ApiException(HttpStatus.CONFLICT, "NO_OWNER", "The case has no recorded owning Legal Officer");
        var def = wf.roles().get(role);
        if (def == null) return new Assigned(id, name, role);
        final String wanted = id;
        if (directory.usersInRole(def.keycloakRole(), null).stream().anyMatch(u -> u.id().equals(wanted))) return new Assigned(id, name, role);
        return pick(wf, role, null, null);       // the officer has left or is inactive
    }
}
