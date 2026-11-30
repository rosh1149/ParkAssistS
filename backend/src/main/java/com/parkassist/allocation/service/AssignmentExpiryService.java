package com.parkassist.allocation.service;

import com.parkassist.allocation.entity.AssignmentStatus;
import com.parkassist.allocation.repository.ParkingAssignmentRepository;
import com.parkassist.parking.entity.ParkingSlotStatus;
import com.parkassist.parking.repository.ParkingAreaRepository;
import com.parkassist.parking.repository.ParkingSlotRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class AssignmentExpiryService {

    private final ParkingAssignmentRepository assignmentRepository;
    private final ParkingAreaRepository areaRepository;
    private final ParkingSlotRepository slotRepository;
    private final com.parkassist.realtime.service.LiveAvailabilityPublisher livePublisher;

    public AssignmentExpiryService(ParkingAssignmentRepository assignmentRepository,
                                   ParkingAreaRepository areaRepository,
                                   ParkingSlotRepository slotRepository,
                                   com.parkassist.realtime.service.LiveAvailabilityPublisher livePublisher) {
        this.assignmentRepository = assignmentRepository;
        this.areaRepository = areaRepository;
        this.slotRepository = slotRepository;
        this.livePublisher = livePublisher;
    }

    @Scheduled(fixedDelayString = "${app.hold.cleanup-interval-ms:30000}")
    @Transactional
    public void expireAssignments() {
        Instant now = Instant.now();
        for (var assignmentId : assignmentRepository.findExpiredAssignmentIds(AssignmentStatus.HELD, now)) expireOne(assignmentId, now);
    }

    public void expireOne(java.util.UUID assignmentId, Instant now) {
        var snapshot = assignmentRepository.findById(assignmentId).orElse(null);
        if (snapshot == null) return;
        var area = areaRepository.findByIdAndFacilityIdForUpdate(snapshot.getArea().getId(), snapshot.getFacility().getId()).orElse(null);
        if (area == null) return;
        var slot = snapshot.getSlot() == null ? null
                : slotRepository.findByIdAndFacilityIdForUpdate(snapshot.getSlot().getId(), snapshot.getFacility().getId()).orElse(null);
        var assignment = assignmentRepository.findByIdAndFacilityIdForUpdate(assignmentId, snapshot.getFacility().getId()).orElse(null);
        if (assignment == null || assignment.getStatus() != AssignmentStatus.HELD || assignment.getExpiresAt().isAfter(now)) return;
        if (slot == null) {
            area.releaseCapacity();
        } else if (slot.getStatus() == ParkingSlotStatus.HELD) {
            slot.setStatus(ParkingSlotStatus.AVAILABLE);
            slot.setHeldUntil(null);
        }
        assignment.setStatus(AssignmentStatus.EXPIRED);
        livePublisher.publishHoldExpired(snapshot.getFacility().getId(), slot != null ? slot.getId() : null, area.getId());
        livePublisher.publishAvailabilitySnapshot(snapshot.getFacility().getId());
    }
}
