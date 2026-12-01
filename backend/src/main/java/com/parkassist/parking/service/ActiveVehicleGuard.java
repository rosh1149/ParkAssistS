package com.parkassist.parking.service;

import com.parkassist.allocation.entity.AssignmentStatus;
import com.parkassist.allocation.repository.ParkingAssignmentRepository;
import com.parkassist.common.exception.ConflictException;
import com.parkassist.common.util.LicensePlates;
import com.parkassist.common.util.VehicleLockService;
import com.parkassist.parking.entity.ParkingSessionStatus;
import com.parkassist.parking.repository.ParkingSessionRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * Prevents a vehicle from holding two places at once in the same facility: no second active session, and no
 * second live slot hold from another gate. Runs under a per-plate advisory lock so concurrent gates serialise.
 */
@Component
public class ActiveVehicleGuard {
    private static final DateTimeFormatter SINCE = DateTimeFormatter.ofPattern("dd MMM, HH:mm 'UTC'").withZone(ZoneId.of("UTC"));

    private final ParkingSessionRepository sessionRepository;
    private final ParkingAssignmentRepository assignmentRepository;
    private final VehicleLockService lockService;

    public ActiveVehicleGuard(ParkingSessionRepository sessionRepository, ParkingAssignmentRepository assignmentRepository,
                              VehicleLockService lockService) {
        this.sessionRepository = sessionRepository;
        this.assignmentRepository = assignmentRepository;
        this.lockService = lockService;
    }

    /**
     * @param ignoreAssignmentId the caller's own hold, which is allowed to exist (may be null)
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void assertCanEnter(UUID facilityId, String licensePlate, UUID ignoreAssignmentId) {
        String key = LicensePlates.matchKey(licensePlate);
        if (key.isEmpty()) return;
        lockService.lockPlate(facilityId, key);
        var active = sessionRepository.findByPlateKeyAndStatus(facilityId, key, ParkingSessionStatus.ACTIVE);
        if (!active.isEmpty()) {
            var session = active.get(0);
            throw new ConflictException("DUPLICATE_ACTIVE_ENTRY", "Vehicle " + session.getVehicle().getLicensePlate()
                    + " is already parked here (ticket " + session.getTicket().getTicketNumber()
                    + ", since " + SINCE.format(session.getEntryTime()) + "). Process its exit first.");
        }
        boolean otherHold = assignmentRepository.findLiveHoldsByPlateKey(facilityId, key, AssignmentStatus.HELD, Instant.now())
                .stream().anyMatch(assignment -> !assignment.getId().equals(ignoreAssignmentId));
        if (otherHold) {
            throw new ConflictException("DUPLICATE_ACTIVE_ENTRY", "A slot is already on hold for vehicle "
                    + licensePlate + " at another gate. Wait for it to complete or expire.");
        }
    }
}
