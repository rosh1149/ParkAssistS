package com.parkassist.detection.repository;

import com.parkassist.detection.entity.SecurityAlert;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SecurityAlertRepository extends JpaRepository<SecurityAlert, UUID> {
    List<SecurityAlert> findAllByFacilityIdAndResolvedFalseOrderByCreatedAtDesc(UUID facilityId);
    List<SecurityAlert> findAllByFacilityIdOrderByCreatedAtDesc(UUID facilityId);
    Optional<SecurityAlert> findByIdAndFacilityId(UUID id, UUID facilityId);
}
