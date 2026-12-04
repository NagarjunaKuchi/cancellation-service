package ug.go.nira.cancellation.service;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import ug.go.nira.cancellation.security.Actor;

/** Writes the append-only event log. */
public interface CaseHistoryService {
    int nextSequence(UUID caseId);
    void record(UUID caseId, int seq, String action, String fromStatus, String toStatus, Actor actor, String comment,
                Map<String, Object> details, OffsetDateTime at);
}
