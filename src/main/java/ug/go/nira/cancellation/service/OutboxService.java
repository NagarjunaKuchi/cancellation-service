package ug.go.nira.cancellation.service;

import java.util.Map;
import java.util.UUID;

/** Reliable hand-off of ID-system calls and notifications. */
public interface OutboxService {
    /** Queues a delivery in the caller's transaction. Re-queuing the same dedupe key is a no-op. */
    void enqueue(UUID caseId, String kind, Map<String, Object> payload, String dedupeKey);
    /** Delivers one batch (at-least-once) and returns how many rows were handled. */
    int deliverBatch();
}
