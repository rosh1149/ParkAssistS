package com.parkassist.parking.repository;

import com.parkassist.parking.entity.ParkingArea;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ParkingAreaRepository extends JpaRepository<ParkingArea, UUID> {

    List<ParkingArea> findAllByFacilityId(UUID facilityId);

    Optional<ParkingArea> findByIdAndFacilityId(UUID id, UUID facilityId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select area from ParkingArea area where area.id = :areaId and area.facility.id = :facilityId")
    Optional<ParkingArea> findByIdAndFacilityIdForUpdate(@Param("areaId") UUID areaId, @Param("facilityId") UUID facilityId);
}
