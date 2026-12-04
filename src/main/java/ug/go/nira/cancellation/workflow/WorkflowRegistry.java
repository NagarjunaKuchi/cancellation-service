package ug.go.nira.cancellation.workflow;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import ug.go.nira.cancellation.common.ApiException;

/** Loads workflow definitions. Published versions are immutable, so they are cached forever; the active version id is re-read every few seconds. */
@Component
public class WorkflowRegistry {
    public record Versioned(int version, WorkflowDef def) {}

    private static final long ACTIVE_TTL_MS = 5_000;
    private final JdbcClient jdbc;
    private final Map<Integer, WorkflowDef> cache = new ConcurrentHashMap<>();
    private volatile int activeVersion = -1;
    private volatile long activeAt = 0;

    public WorkflowRegistry(JdbcClient jdbc) { this.jdbc = jdbc; }

    public Versioned active() {
        long now = System.currentTimeMillis();
        if (activeVersion < 0 || now - activeAt > ACTIVE_TTL_MS) refreshActive();
        return get(activeVersion);
    }

    public void refreshActive() {
        Integer v = jdbc.sql("SELECT version FROM cs_workflow_config WHERE state = 'ACTIVE'").query(Integer.class).optional().orElse(null);
        if (v == null) throw new ApiException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "NO_ACTIVE_WORKFLOW", "No active workflow configuration");
        activeVersion = v; activeAt = System.currentTimeMillis();
    }

    public Versioned get(int version) {
        WorkflowDef d = cache.get(version);
        if (d == null) {
            String json = jdbc.sql("SELECT definition::text FROM cs_workflow_config WHERE version = :v").param("v", version)
                    .query(String.class).optional().orElseThrow(() -> ApiException.notFound("Workflow version " + version));
            d = parse(json);
            cache.put(version, d);
        }
        return new Versioned(version, d);
    }

    public static WorkflowDef parse(String json) {
        try { return WorkflowJson.MAPPER.readValue(json, WorkflowDef.class); }
        catch (JacksonException e) { throw ApiException.invalid("BAD_DEFINITION", "Workflow definition cannot be read: " + e.getOriginalMessage()); }
    }
}
