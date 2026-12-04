package ug.go.nira.cancellation.service;

import ug.go.nira.cancellation.workflow.WorkflowDef;

/** Access to versioned workflow definitions. */
public interface WorkflowService {
    record Versioned(int version, WorkflowDef def) {}

    /** The definition new cases start on. */
    Versioned active();
    /** A specific (immutable, cached) version, the one a case is pinned to. */
    Versioned get(int version);
    /** Forgets the cached active version id (after publishing). */
    void refreshActive();
}
