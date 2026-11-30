package com.parkassist.parking.repository;

import com.parkassist.parking.entity.ParkingSession;
import com.parkassist.parking.entity.ParkingSessionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ParkingSessionRepository extends JpaRepository<ParkingSession, UUID> {

    Optional<ParkingSession> findByIdAndFacilityId(UUID id, UUID facilityId);

    Optional<ParkingSession> findFirstByFacilityIdAndTicketTicketNumberAndStatus(UUID facilityId, String ticketNumber, ParkingSessionStatus status);

    List<ParkingSession> findAllByFacilityIdAndVehicleLicensePlateIgnoreCaseAndStatus(UUID facilityId, String licensePlate, ParkingSessionStatus status);

    Optional<ParkingSession> findFirstByFacilityIdAndVehicleLicensePlateIgnoreCaseAndStatus(UUID facilityId, String licensePlate, ParkingSessionStatus status);

    List<ParkingSession> findAllByFacilityId(UUID facilityId);

    long countByAreaIdAndStatus(UUID areaId, ParkingSessionStatus status);

    boolean existsByAreaIdAndStatus(UUID areaId, ParkingSessionStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from ParkingSession session where session.id = :sessionId and session.facility.id = :facilityId")
    Optional<ParkingSession> findByIdAndFacilityIdForUpdate(@Param("sessionId") UUID sessionId, @Param("facilityId") UUID facilityId);
}
