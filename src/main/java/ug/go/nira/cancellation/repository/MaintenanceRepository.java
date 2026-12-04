package ug.go.nira.cancellation.repository;

/** Database housekeeping that has no entity: advisory locks and event-partition upkeep. */
public interface MaintenanceRepository {
    /** Transaction-scoped advisory lock; true if acquired. Released automatically at commit/rollback. */
    boolean tryAdvisoryTransactionLock(long key);
    void ensureEventPartitions(int monthsAhead);
}
