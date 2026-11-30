package com.parkassist.common.util;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Serialises entry operations for the same vehicle within a facility using a PostgreSQL transaction-scoped
 * advisory lock, so two gates cannot open two active sessions for one registration number at the same time.
 */
@Component
public class VehicleLockService {
    @PersistenceContext
    private EntityManager entityManager;

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockPlate(UUID facilityId, String plateKey) {
        entityManager.createNativeQuery("select count(*) from (select pg_advisory_xact_lock(hashtextextended(:k, 0))) lock_holder")
                .setParameter("k", "parkassist:plate:" + facilityId + ":" + plateKey)
                .getSingleResult();
    }
}
