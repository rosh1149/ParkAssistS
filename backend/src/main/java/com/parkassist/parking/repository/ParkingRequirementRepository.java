package com.parkassist.parking.repository;

import com.parkassist.parking.entity.ParkingRequirement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ParkingRequirementRepository extends JpaRepository<ParkingRequirement, UUID> {

    Optional<ParkingRequirement> findByIdAndVehicleId(UUID id, UUID vehicleId);

    boolean existsByRequestedFeatureId(UUID featureId);
}
