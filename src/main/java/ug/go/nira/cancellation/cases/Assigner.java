package ug.go.nira.cancellation.cases;

import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import ug.go.nira.cancellation.common.ApiException;
import ug.go.nira.cancellation.integration.UserDirectory;
import ug.go.nira.cancellation.workflow.WorkflowDef;
import ug.go.nira.cancellation.workflow.WorkflowDef.Assignee;

/** Resolves who a case is assigned to. Round-robin position is kept in cs_assignment_cursor under a row lock so pods agree. */
@Component
public class Assigner {
    public record Assigned(String id, String name, String role) {}

    private final JdbcClient jdbc;
    private final UserDirectory directory;
    public Assigner(JdbcClient jdbc, UserDirectory directory) { this.jdbc = jdbc; this.directory = directory; }

    /** Must run inside the caller's transaction (the cursor row lock is held until commit). Returns null for KEEP. */
    public Assigned resolve(WorkflowDef wf, Assignee rule, String reporterId, Map<String, Object> attrs, Map<String, Object> data) {
        if (rule == null || "KEEP".equals(rule.strategy())) return null;
        if ("LEGAL_OWNER".equals(rule.strategy())) {
            Object id = attrs.get("ownerId");
            if (id != null) return new Assigned(id.toString(), String.valueOf(attrs.get("ownerName")), String.valueOf(attrs.getOrDefault("ownerRole", "LEGAL_OFFICER")));
            throw new ApiException(HttpStatus.CONFLICT, "NO_OWNER", "The case has no recorded owning Legal Officer");
        }
        var role = wf.roles().get(rule.role());
        String unit = null;
        if (rule.unitFrom() != null && data != null && data.get(rule.unitFrom()) != null) unit = data.get(rule.unitFrom()).toString();
        List<UserDirectory.DirUser> pool = new ArrayList<>(directory.usersInRole(role.keycloakRole(), unit));
        if (rule.excludeReporter() && reporterId != null) pool.removeIf(u -> u.id().equals(reporterId));
        if (pool.isEmpty()) throw new ApiException(HttpStatus.CONFLICT, "NO_ASSIGNEE_AVAILABLE",
                "No user available in role " + role.label() + (unit == null ? "" : " for unit " + unit));
        String key = rule.role() + ":" + (unit == null ? "*" : unit);
        jdbc.sql("INSERT INTO cs_assignment_cursor(pool_key) VALUES (:k) ON CONFLICT DO NOTHING").param("k", key).update();
        String last = jdbc.sql("SELECT last_user_id FROM cs_assignment_cursor WHERE pool_key=:k FOR UPDATE").param("k", key)
                .query(String.class).optional().orElse(null);
        UserDirectory.DirUser next = pool.stream().filter(u -> last == null || u.id().compareTo(last) > 0).findFirst().orElse(pool.get(0));
        jdbc.sql("UPDATE cs_assignment_cursor SET last_user_id=:u, updated_at=now() WHERE pool_key=:k").param("u", next.id()).param("k", key).update();
        return new Assigned(next.id(), next.name(), rule.role());
    }
}
