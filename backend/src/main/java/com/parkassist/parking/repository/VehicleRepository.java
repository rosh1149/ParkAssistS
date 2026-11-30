package com.parkassist.parking.repository;

import com.parkassist.parking.entity.Vehicle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VehicleRepository extends JpaRepository<Vehicle, UUID> {

    List<Vehicle> findAllByLicensePlateIgnoreCase(String licensePlate);

    Optional<Vehicle> findFirstByLicensePlateIgnoreCase(String licensePlate);

    Optional<Vehicle> findFirstByFacilityIdAndLicensePlateIgnoreCase(UUID facilityId, String licensePlate);

    Optional<Vehicle> findByIdAndFacilityId(UUID id, UUID facilityId);
}
