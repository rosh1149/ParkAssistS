package com.parkassist.allocation.repository;

import com.parkassist.allocation.entity.AssignmentStatus;
import com.parkassist.allocation.entity.ParkingAssignment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ParkingAssignmentRepository extends JpaRepository<ParkingAssignment, UUID> {

    Optional<ParkingAssignment> findByIdAndFacilityId(UUID assignmentId, UUID facilityId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select assignment from ParkingAssignment assignment where assignment.id = :assignmentId and assignment.facility.id = :facilityId")
    Optional<ParkingAssignment> findByIdAndFacilityIdForUpdate(@Param("assignmentId") UUID assignmentId, @Param("facilityId") UUID facilityId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select assignment from ParkingAssignment assignment where assignment.area.id = :areaId and assignment.status = :status and assignment.expiresAt <= :now")
    List<ParkingAssignment> findExpiredByAreaIdForUpdate(@Param("areaId") UUID areaId, @Param("status") AssignmentStatus status, @Param("now") Instant now);

    @Query("select assignment.id from ParkingAssignment assignment where assignment.status = :status and assignment.expiresAt <= :now")
    List<UUID> findExpiredAssignmentIds(@Param("status") AssignmentStatus status, @Param("now") Instant now);

    Optional<ParkingAssignment> findFirstBySlotIdAndStatus(UUID slotId, AssignmentStatus status);

    @Query("""
            select assignment from ParkingAssignment assignment join assignment.vehicle vehicle
            where assignment.facility.id = :facilityId and assignment.status = :status and assignment.expiresAt > :now
              and upper(function('regexp_replace', vehicle.licensePlate, '[^A-Za-z0-9]', '', 'g')) = :plateKey
            """)
    List<ParkingAssignment> findLiveHoldsByPlateKey(@Param("facilityId") UUID facilityId, @Param("plateKey") String plateKey,
                                                    @Param("status") AssignmentStatus status, @Param("now") Instant now);
}
