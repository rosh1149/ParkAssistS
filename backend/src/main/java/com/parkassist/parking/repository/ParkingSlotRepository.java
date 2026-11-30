package com.parkassist.parking.repository;

import com.parkassist.parking.entity.ParkingSlot;
import com.parkassist.parking.entity.ParkingSlotStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ParkingSlotRepository extends JpaRepository<ParkingSlot, UUID> {

    List<ParkingSlot> findAllByAreaId(UUID areaId);

    List<ParkingSlot> findAllByAreaFacilityIdAndAreaId(UUID facilityId, UUID areaId);

    List<ParkingSlot> findAllByAreaFacilityIdAndAreaIdAndStatus(UUID facilityId, UUID areaId, ParkingSlotStatus status);

    List<ParkingSlot> findAllByAreaFacilityId(UUID facilityId);

    List<ParkingSlot> findAllByAreaFacilityIdAndStatus(UUID facilityId, ParkingSlotStatus status);

    Optional<ParkingSlot> findByIdAndAreaFacilityId(UUID id, UUID facilityId);

    boolean existsByAreaIdAndSlotNumberIgnoreCase(UUID areaId, String slotNumber);

    Optional<ParkingSlot> findByAreaIdAndSlotNumberIgnoreCase(UUID areaId, String slotNumber);

    long countByAreaId(UUID areaId);

    long countByAreaIdAndStatus(UUID areaId, ParkingSlotStatus status);

    void deleteAllByAreaId(UUID areaId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select slot from ParkingSlot slot where slot.id = :slotId and slot.area.facility.id = :facilityId")
    Optional<ParkingSlot> findByIdAndFacilityIdForUpdate(@Param("slotId") UUID slotId, @Param("facilityId") UUID facilityId);
}
