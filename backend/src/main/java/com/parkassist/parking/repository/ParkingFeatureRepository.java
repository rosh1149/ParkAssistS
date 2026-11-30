package com.parkassist.parking.repository;

import com.parkassist.parking.entity.ParkingFeature;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface ParkingFeatureRepository extends JpaRepository<ParkingFeature, UUID> {

    List<ParkingFeature> findAllByFacilityId(UUID facilityId);

    List<ParkingFeature> findAllByIdInAndFacilityId(Collection<UUID> ids, UUID facilityId);

    Optional<ParkingFeature> findByIdAndFacilityId(UUID id, UUID facilityId);

    boolean existsByFacilityIdAndFeatureNameIgnoreCase(UUID facilityId, String featureName);
}
