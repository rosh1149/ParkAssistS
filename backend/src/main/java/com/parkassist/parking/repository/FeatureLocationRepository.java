package com.parkassist.parking.repository;

import com.parkassist.parking.entity.FeatureLocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface FeatureLocationRepository extends JpaRepository<FeatureLocation, UUID> {
    List<FeatureLocation> findAllByAreaId(UUID areaId);

    List<FeatureLocation> findAllByFeatureIdOrderBySortOrderAsc(UUID featureId);
}
