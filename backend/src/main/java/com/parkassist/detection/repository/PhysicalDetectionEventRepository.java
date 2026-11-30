package com.parkassist.detection.repository;

import com.parkassist.detection.entity.PhysicalDetectionEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PhysicalDetectionEventRepository extends JpaRepository<PhysicalDetectionEvent, UUID> {
    List<PhysicalDetectionEvent> findAllByFacilityIdOrderByDetectedAtDesc(UUID facilityId);
    List<PhysicalDetectionEvent> findTop20ByFacilityIdOrderByDetectedAtDesc(UUID facilityId);
}
