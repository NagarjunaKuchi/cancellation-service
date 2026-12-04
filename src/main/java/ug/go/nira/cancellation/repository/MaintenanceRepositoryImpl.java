package ug.go.nira.cancellation.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

@Repository
class MaintenanceRepositoryImpl implements MaintenanceRepository {
    @PersistenceContext private EntityManager em;

    @Override public boolean tryAdvisoryTransactionLock(long key) {
        return (Boolean) em.createNativeQuery("select pg_try_advisory_xact_lock(:k)").setParameter("k", key).getSingleResult();
    }
    @Override public void ensureEventPartitions(int monthsAhead) {
        em.createNativeQuery("select cs_ensure_event_partitions(:m)").setParameter("m", monthsAhead).getSingleResult();
    }
}
