package com.parkassist.platform.repository;

import com.parkassist.platform.entity.PlatformAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.UUID;

public interface PlatformAuditLogRepository extends JpaRepository<PlatformAuditLog, UUID>, JpaSpecificationExecutor<PlatformAuditLog> {
    List<PlatformAuditLog> findTop50ByFacilityIdOrderByCreatedAtDesc(UUID facilityId);

    List<PlatformAuditLog> findTop50ByActorUserIdOrEntityIdOrderByCreatedAtDesc(UUID actorUserId, String entityId);
}
