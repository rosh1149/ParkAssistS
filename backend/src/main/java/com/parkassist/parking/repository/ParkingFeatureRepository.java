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

    boolean existsByFacilityIdAndFeatureNameIgnoreCaseAndIdNot(UUID facilityId, String featureName, UUID id);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "delete from area_feature_mapping where feature_id = :featureId", nativeQuery = true)
    void detachFromAreas(@org.springframework.data.repository.query.Param("featureId") UUID featureId);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "delete from slot_feature_mapping where feature_id = :featureId", nativeQuery = true)
    void detachFromSlots(@org.springframework.data.repository.query.Param("featureId") UUID featureId);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "update feature_locations set area_id = null where area_id = :areaId", nativeQuery = true)
    void detachLocationsFromArea(@org.springframework.data.repository.query.Param("areaId") UUID areaId);
}
