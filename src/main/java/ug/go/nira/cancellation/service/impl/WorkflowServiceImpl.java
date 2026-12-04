package ug.go.nira.cancellation.service.impl;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import ug.go.nira.cancellation.common.ApiException;
import ug.go.nira.cancellation.domain.WorkflowConfigEntity;
import ug.go.nira.cancellation.repository.WorkflowConfigRepository;
import ug.go.nira.cancellation.service.WorkflowService;
import ug.go.nira.cancellation.workflow.WorkflowDef;
import ug.go.nira.cancellation.workflow.WorkflowJson;

/** Published versions are immutable, so they are cached for good; only the active version id is re-read every few seconds. */
@Service
@RequiredArgsConstructor
class WorkflowServiceImpl implements WorkflowService {
    private static final long ACTIVE_TTL_MS = 5_000;

    private final WorkflowConfigRepository repository;
    private final Map<Integer, WorkflowDef> cache = new ConcurrentHashMap<>();
    private volatile int activeVersion = -1;
    private volatile long activeLoadedAt = 0;

    @Override
    public Versioned active() {
        if (activeVersion < 0 || System.currentTimeMillis() - activeLoadedAt > ACTIVE_TTL_MS) refreshActive();
        return get(activeVersion);
    }

    @Override
    public void refreshActive() {
        int v = repository.findByState(WorkflowConfigEntity.ACTIVE).map(WorkflowConfigEntity::getVersion)
                .orElseThrow(() -> new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "NO_ACTIVE_WORKFLOW", "No active workflow configuration"));
        activeVersion = v;
        activeLoadedAt = System.currentTimeMillis();
    }

    @Override
    public Versioned get(int version) {
        WorkflowDef def = cache.get(version);
        if (def == null) {
            def = WorkflowJson.parse(repository.findById(version).orElseThrow(() -> ApiException.notFound("Workflow version " + version)).getDefinition());
            cache.put(version, def);
        }
        return new Versioned(version, def);
    }
}
