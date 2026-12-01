package com.parkassist.audit.repository;

import com.parkassist.audit.entity.AuditActionType;
import com.parkassist.audit.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {

    List<AuditLog> findAllByFacilityIdOrderByCreatedAtDesc(UUID facilityId);

    List<AuditLog> findAllByFacilityIdAndActionTypeOrderByCreatedAtDesc(UUID facilityId, AuditActionType actionType);

    List<AuditLog> findAllByFacilityIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(UUID facilityId, Instant from);

    List<AuditLog> findTop30ByFacilityIdOrderByCreatedAtDesc(UUID facilityId);

    List<AuditLog> findTop30ByActorUserIdOrderByCreatedAtDesc(UUID actorUserId);
}
