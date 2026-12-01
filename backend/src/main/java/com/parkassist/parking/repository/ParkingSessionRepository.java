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

    Optional<ParkingSession> findFirstByFacilityIdAndTicketTicketNumber(UUID facilityId, String ticketNumber);

    long countByAreaIdAndStatus(UUID areaId, ParkingSessionStatus status);

    boolean existsByAreaIdAndStatus(UUID areaId, ParkingSessionStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from ParkingSession session where session.id = :sessionId and session.facility.id = :facilityId")
    Optional<ParkingSession> findByIdAndFacilityIdForUpdate(@Param("sessionId") UUID sessionId, @Param("facilityId") UUID facilityId);

    /**
     * Active sessions whose vehicle plate matches the separator-free key. Works for legacy rows stored with
     * spaces/hyphens/lower-case because the comparison normalises the stored value as well.
     */
    @Query("""
            select session from ParkingSession session join fetch session.vehicle vehicle
            where session.facility.id = :facilityId and session.status = :status
              and upper(function('regexp_replace', vehicle.licensePlate, '[^A-Za-z0-9]', '', 'g')) = :plateKey
            order by session.entryTime desc
            """)
    List<ParkingSession> findByPlateKeyAndStatus(@Param("facilityId") UUID facilityId, @Param("plateKey") String plateKey,
                                                 @Param("status") ParkingSessionStatus status);

    @Query("""
            select session from ParkingSession session
            join fetch session.vehicle join fetch session.area left join fetch session.slot join fetch session.ticket
            where session.facility.id = :facilityId
              and session.entryTime < :to and (session.exitTime is null or session.exitTime >= :from)
            """)
    List<ParkingSession> findOverlapping(@Param("facilityId") UUID facilityId, @Param("from") java.time.Instant from,
                                         @Param("to") java.time.Instant to);

    @Query("""
            select session from ParkingSession session
            join fetch session.vehicle join fetch session.area left join fetch session.slot join fetch session.ticket
            where session.facility.id = :facilityId and session.status = :status
            order by session.entryTime desc
            """)
    List<ParkingSession> findAllByFacilityIdAndStatusFetched(@Param("facilityId") UUID facilityId,
                                                            @Param("status") ParkingSessionStatus status);

    @Query("""
            select session from ParkingSession session
            join fetch session.vehicle join fetch session.area left join fetch session.slot join fetch session.ticket
            where session.facility.id = :facilityId order by session.entryTime desc limit 20
            """)
    List<ParkingSession> findRecentByFacilityId(@Param("facilityId") UUID facilityId);

    @Query("""
            select session from ParkingSession session
            join fetch session.vehicle join fetch session.area join fetch session.facility
            where session.entryTime < :to and (session.exitTime is null or session.exitTime >= :from)
              and session.facility.id in :facilityIds
            """)
    List<ParkingSession> findOverlappingInFacilities(@Param("facilityIds") java.util.Collection<UUID> facilityIds,
                                                     @Param("from") java.time.Instant from, @Param("to") java.time.Instant to);
}
