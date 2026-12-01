package com.parkassist.allocation.service;

import com.parkassist.allocation.dto.AssignParkingRequest;
import com.parkassist.allocation.dto.AssignmentResponse;
import com.parkassist.allocation.entity.AssignmentStatus;
import com.parkassist.allocation.entity.ParkingAssignment;
import com.parkassist.allocation.repository.ParkingAssignmentRepository;
import com.parkassist.audit.entity.AuditActionType;
import com.parkassist.audit.service.AuditService;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.common.exception.BusinessRuleException;
import com.parkassist.common.exception.ConflictException;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.repository.FacilityRepository;
import com.parkassist.parking.entity.ParkingArea;
import com.parkassist.parking.entity.ParkingAreaType;
import com.parkassist.parking.entity.ParkingRequirement;
import com.parkassist.parking.entity.ParkingSlot;
import com.parkassist.parking.entity.ParkingSlotStatus;
import com.parkassist.parking.entity.RequirementPreference;
import com.parkassist.parking.entity.Vehicle;
import com.parkassist.parking.repository.ParkingAreaRepository;
import com.parkassist.parking.repository.ParkingFeatureRepository;
import com.parkassist.parking.repository.ParkingRequirementRepository;
import com.parkassist.parking.repository.ParkingSlotRepository;
import com.parkassist.parking.repository.VehicleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class AssignmentService {

    private final ParkingAssignmentRepository assignmentRepository;
    private final ParkingAreaRepository areaRepository;
    private final ParkingSlotRepository slotRepository;
    private final ParkingFeatureRepository featureRepository;
    private final VehicleRepository vehicleRepository;
    private final ParkingRequirementRepository requirementRepository;
    private final FacilityRepository facilityRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final com.parkassist.realtime.service.LiveAvailabilityPublisher livePublisher;
    private final com.parkassist.parking.service.ActiveVehicleGuard activeVehicleGuard;
    private final com.parkassist.pricing.service.PricingService pricingService;

    public AssignmentService(ParkingAssignmentRepository assignmentRepository, ParkingAreaRepository areaRepository,
                             ParkingSlotRepository slotRepository, ParkingFeatureRepository featureRepository,
                             VehicleRepository vehicleRepository, ParkingRequirementRepository requirementRepository,
                             FacilityRepository facilityRepository, UserRepository userRepository,
                             AuditService auditService,
                             @org.springframework.context.annotation.Lazy com.parkassist.realtime.service.LiveAvailabilityPublisher livePublisher,
                             com.parkassist.parking.service.ActiveVehicleGuard activeVehicleGuard,
                             com.parkassist.pricing.service.PricingService pricingService) {
        this.activeVehicleGuard = activeVehicleGuard;
        this.pricingService = pricingService;
        this.assignmentRepository = assignmentRepository;
        this.areaRepository = areaRepository;
        this.slotRepository = slotRepository;
        this.featureRepository = featureRepository;
        this.vehicleRepository = vehicleRepository;
        this.requirementRepository = requirementRepository;
        this.facilityRepository = facilityRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.livePublisher = livePublisher;
    }

    @Transactional
    public AssignmentResponse assign(UUID facilityId, UUID userId, AssignParkingRequest request) {
                if ((request.preference() == RequirementPreference.FEATURE) != (request.requestedFeatureId() != null)) {
                        throw new BusinessRuleException("A requested feature is required only for FEATURE preference");
                }
        Facility facility = facilityRepository.findById(facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
        User actor = userRepository.findByIdAndFacilityId(userId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Entry user not found"));
        Vehicle vehicle = vehicleRepository.findByIdAndFacilityId(request.vehicleId(), facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));
        ParkingArea area = areaRepository.findByIdAndFacilityIdForUpdate(request.areaId(), facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking area not found"));
        if (area.getStatus().name().equals("BLOCKED")) throw new ConflictException("Parking area is blocked");
        ParkingSlot slot = request.slotId() == null ? null : slotRepository.findByIdAndFacilityIdForUpdate(request.slotId(), facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking slot not found"));
        validateSelection(facilityId, area, slot, vehicle, request);
        activeVehicleGuard.assertCanEnter(facilityId, vehicle.getLicensePlate(), null);
        if (pricingService.findEffectiveRule(facilityId, area.getId(), vehicle.getCategory(), vehicle.isElectric()).isEmpty()) {
            throw new BusinessRuleException("NO_PRICING_RULE", "No pricing rule covers " + vehicle.getCategory().name().replace('_', '-').toLowerCase()
                    + (vehicle.isElectric() ? " EV" : "") + " vehicles in " + area.getName() + ". Ask an administrator to add one before issuing tickets.");
        }

        Instant now = Instant.now();
        if (slot != null) {
            assignmentRepository.findFirstBySlotIdAndStatus(slot.getId(), AssignmentStatus.HELD)
                    .filter(existing -> !existing.getExpiresAt().isAfter(now))
                    .ifPresent(expired -> {
                        slot.setStatus(ParkingSlotStatus.AVAILABLE);
                        slot.setHeldUntil(null);
                        expired.setStatus(AssignmentStatus.EXPIRED);
                    });
            if (slot.getStatus() != ParkingSlotStatus.AVAILABLE) {
                String slotLabel = slot.getSlotNumber() != null ? "Slot " + slot.getSlotNumber() : "Parking slot";
                throw new ConflictException(slotLabel + " is no longer available. Please request a new recommendation.");
            }
            slot.setStatus(ParkingSlotStatus.HELD);
        } else {
            if (area.getAreaType() != ParkingAreaType.CAPACITY_BASED) throw new BusinessRuleException("Slot-based areas require a specific slot");
            var expiredAssignments = assignmentRepository.findExpiredByAreaIdForUpdate(area.getId(), AssignmentStatus.HELD, now);
            expiredAssignments.stream().filter(assignment -> assignment.getSlot() == null).forEach(assignment -> {
                assignment.setStatus(AssignmentStatus.EXPIRED);
                area.releaseCapacity();
            });
            if (area.getCurrentOccupancy() >= area.getMaxCapacity()) {
                throw new ConflictException("Parking area " + area.getName() + " is at full capacity. Please request a new recommendation.");
            }
            area.reserveCapacity();
        }
        Instant expiresAt = now.plusSeconds(facility.getHoldTimeoutSeconds());
        if (slot != null) slot.setHeldUntil(expiresAt);
        ParkingRequirement requirement = requirementRepository.save(new ParkingRequirement(
                vehicle, request.preference(), request.requestedFeatureId() == null ? null
                        : featureRepository.findByIdAndFacilityId(request.requestedFeatureId(), facilityId)
                                .orElseThrow(() -> new ResourceNotFoundException("Requested feature not found"))));
        ParkingAssignment assignment = assignmentRepository.save(new ParkingAssignment(
                facility, vehicle, area, slot, actor, requirement, expiresAt));

        if (isOverride(request)) {
            ParkingSlot recommendedSlot = request.recommendedSlotId() == null ? null
                    : slotRepository.findByIdAndAreaFacilityId(request.recommendedSlotId(), facilityId).orElse(null);
            auditService.record(facility, actor, AuditActionType.MANUAL_OVERRIDE, recommendedSlot, slot,
                    "Recommended area=" + request.recommendedAreaId() + "; selected area=" + area.getId());
        }
        livePublisher.publishAvailabilitySnapshot(facilityId);
        return new AssignmentResponse(assignment.getId(), assignment.getStatus(), expiresAt, area.getId(), slot == null ? null : slot.getId());
    }

    private void validateSelection(UUID facilityId, ParkingArea area, ParkingSlot slot, Vehicle vehicle, AssignParkingRequest request) {
        if (!vehicle.getFacility().getId().equals(facilityId)) throw new ResourceNotFoundException("Vehicle not found");
        if ((area.getAreaType() == ParkingAreaType.SLOT_BASED) != (slot != null)) throw new BusinessRuleException("The selected location does not match the area's parking model");
        if (slot != null && !slot.getArea().getId().equals(area.getId())) throw new ResourceNotFoundException("Parking slot not found");
        if (slot == null && (!area.getSupportedCategories().contains(vehicle.getCategory())
                || (vehicle.isElectric() && !area.isSupportsEv()))) throw new ConflictException("Vehicle is not compatible with this area");
        if (slot != null && (!(slot.getSupportedCategories().contains(vehicle.getCategory()) || area.getSupportedCategories().contains(vehicle.getCategory()))
                || (vehicle.isElectric() && !slot.isSupportsEv() && !area.isSupportsEv()))) throw new ConflictException("Vehicle is not compatible with this slot");
    }

    private boolean isOverride(AssignParkingRequest request) {
        return !request.areaId().equals(request.recommendedAreaId())
                || (request.slotId() == null ? request.recommendedSlotId() != null : !request.slotId().equals(request.recommendedSlotId()));
    }
}
