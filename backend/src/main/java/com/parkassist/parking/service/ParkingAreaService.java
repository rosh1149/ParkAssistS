package com.parkassist.parking.service;

import com.parkassist.allocation.entity.AssignmentStatus;
import com.parkassist.allocation.repository.ParkingAssignmentRepository;
import com.parkassist.common.exception.BusinessRuleException;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.repository.FacilityRepository;
import com.parkassist.parking.dto.ParkingAreaRequest;
import com.parkassist.parking.dto.ParkingAreaResponse;
import com.parkassist.parking.entity.ParkingArea;
import com.parkassist.parking.entity.ParkingAreaStatus;
import com.parkassist.parking.entity.ParkingAreaType;
import com.parkassist.parking.entity.ParkingFeature;
import com.parkassist.parking.entity.ParkingSessionStatus;
import com.parkassist.parking.entity.ParkingSlot;
import com.parkassist.parking.entity.ParkingSlotStatus;
import com.parkassist.parking.repository.ParkingAreaRepository;
import com.parkassist.parking.repository.ParkingFeatureRepository;
import com.parkassist.parking.repository.ParkingSessionRepository;
import com.parkassist.parking.repository.ParkingSlotRepository;
import com.parkassist.parking.repository.ParkingSlotStatusHistoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ParkingAreaService {

    private final ParkingAreaRepository areaRepository;
    private final FacilityRepository facilityRepository;
    private final ParkingFeatureRepository featureRepository;
    private final ParkingSlotRepository slotRepository;
    private final ParkingSessionRepository sessionRepository;
    private final ParkingSlotStatusHistoryRepository historyRepository;
    private final ParkingAssignmentRepository assignmentRepository;
    private final com.parkassist.realtime.service.LiveAvailabilityPublisher livePublisher;

    public ParkingAreaService(
            ParkingAreaRepository areaRepository,
            FacilityRepository facilityRepository,
            ParkingFeatureRepository featureRepository,
            ParkingSlotRepository slotRepository,
            ParkingSessionRepository sessionRepository,
            ParkingSlotStatusHistoryRepository historyRepository,
            ParkingAssignmentRepository assignmentRepository,
            @org.springframework.context.annotation.Lazy com.parkassist.realtime.service.LiveAvailabilityPublisher livePublisher
    ) {
        this.areaRepository = areaRepository;
        this.facilityRepository = facilityRepository;
        this.featureRepository = featureRepository;
        this.slotRepository = slotRepository;
        this.sessionRepository = sessionRepository;
        this.historyRepository = historyRepository;
        this.assignmentRepository = assignmentRepository;
        this.livePublisher = livePublisher;
    }

    @Transactional
    public ParkingAreaResponse create(UUID facilityId, ParkingAreaRequest request) {
        Facility facility = facilityRepository.findById(facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
        validateArea(request);
        ParkingArea area = new ParkingArea(facility, request.name().trim(), request.areaType(), request.maxCapacity());
        if (request.status() != null) area.setStatus(request.status());
        area.setSupportsEv(request.supportsEv());
        area.setSupportedCategories(request.supportedCategories() == null ? Set.of() : request.supportedCategories());
        area.getFeatures().addAll(loadFeatures(facilityId, request.featureIds()));
        var res = response(areaRepository.save(area));
        livePublisher.publishAvailabilitySnapshot(facilityId);
        return res;
    }

    @Transactional(readOnly = true)
    public List<ParkingAreaResponse> list(UUID facilityId) {
        return areaRepository.findAllByFacilityId(facilityId).stream().map(this::response).toList();
    }

    @Transactional(readOnly = true)
    public ParkingAreaResponse getById(UUID facilityId, UUID areaId) {
        ParkingArea area = areaRepository.findByIdAndFacilityId(areaId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking area not found"));
        return response(area);
    }

    @Transactional
    public ParkingAreaResponse update(UUID facilityId, UUID areaId, ParkingAreaRequest request) {
        ParkingArea area = areaRepository.findByIdAndFacilityId(areaId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking area not found"));
        if (area.getAreaType() != request.areaType()) {
            throw new BusinessRuleException("Parking area type cannot be changed after creation");
        }
        validateArea(request);
        area.setName(request.name().trim());
        area.configureCapacity(request.maxCapacity());
        if (request.status() != null) area.setStatus(request.status());
        area.setSupportsEv(request.supportsEv());
        area.setSupportedCategories(request.supportedCategories() == null ? Set.of() : request.supportedCategories());
        area.getFeatures().clear();
        area.getFeatures().addAll(loadFeatures(facilityId, request.featureIds()));
        var res = response(area);
        livePublisher.publishAvailabilitySnapshot(facilityId);
        return res;
    }

    @Transactional
    public ParkingAreaResponse toggleStatus(UUID facilityId, UUID areaId, ParkingAreaStatus newStatus) {
        ParkingArea area = areaRepository.findByIdAndFacilityId(areaId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking area not found"));
        if (newStatus == ParkingAreaStatus.FULL) {
            throw new BusinessRuleException("FULL status is derived automatically from occupancy");
        }
        area.setStatus(newStatus);
        var res = response(area);
        livePublisher.publishAvailabilitySnapshot(facilityId);
        return res;
    }

    @Transactional
    public void delete(UUID facilityId, UUID areaId) {
        ParkingArea area = areaRepository.findByIdAndFacilityId(areaId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking area not found"));

        // 1. Prevent deleting areas that contain active parking sessions
        if (sessionRepository.existsByAreaIdAndStatus(areaId, ParkingSessionStatus.ACTIVE)) {
            throw new BusinessRuleException("CANNOT_DELETE_AREA",
                    "Cannot delete parking area '" + area.getName() + "' because it contains active parking sessions. Please check out all active vehicles first.");
        }

        // 2. Check if any slot is currently held or occupied
        long occupiedOrHeldSlots = slotRepository.countByAreaIdAndStatus(areaId, ParkingSlotStatus.OCCUPIED)
                + slotRepository.countByAreaIdAndStatus(areaId, ParkingSlotStatus.HELD);
        if (occupiedOrHeldSlots > 0) {
            throw new BusinessRuleException("CANNOT_DELETE_AREA",
                    "Cannot delete parking area '" + area.getName() + "' because it contains occupied or held slots.");
        }

        // 3. Clean up slots and history
        List<ParkingSlot> slots = slotRepository.findAllByAreaId(areaId);
        for (ParkingSlot slot : slots) {
            historyRepository.deleteAllBySlotId(slot.getId());
        }
        slotRepository.deleteAll(slots);

        // 4. Keep feature locations but detach them from the area being removed
        featureRepository.detachLocationsFromArea(areaId);

        // 5. Delete area
        areaRepository.delete(area);
        livePublisher.publishAvailabilitySnapshot(facilityId);
    }

    private void validateArea(ParkingAreaRequest request) {
        if (request.status() == ParkingAreaStatus.FULL) {
            throw new BusinessRuleException("FULL status is derived from occupancy and cannot be configured");
        }
        if (request.areaType() == ParkingAreaType.CAPACITY_BASED && (request.maxCapacity() == null || request.maxCapacity() <= 0)) {
            throw new BusinessRuleException("Capacity-based areas require positive capacity");
        }
        if (request.areaType() == ParkingAreaType.SLOT_BASED && request.maxCapacity() != null) {
            throw new BusinessRuleException("Slot-based areas cannot define max capacity");
        }
    }

    private Set<ParkingFeature> loadFeatures(UUID facilityId, Set<UUID> featureIds) {
        if (featureIds == null || featureIds.isEmpty()) return Set.of();
        Set<ParkingFeature> features = featureRepository.findAllByIdInAndFacilityId(featureIds, facilityId).stream()
                .collect(Collectors.toSet());
        if (features.size() != featureIds.size()) throw new ResourceNotFoundException("One or more parking features were not found");
        return features;
    }

    private ParkingAreaResponse response(ParkingArea area) {
        Set<String> featureNames = area.getFeatures().stream().map(ParkingFeature::getFeatureName).collect(Collectors.toSet());

        int totalSpaces;
        int occupiedSpaces;
        int heldSpaces = 0;
        int blockedSpaces = 0;
        int availableSpaces;

        if (area.getAreaType() == ParkingAreaType.CAPACITY_BASED) {
            totalSpaces = area.getMaxCapacity() != null ? area.getMaxCapacity() : 0;
            occupiedSpaces = area.getCurrentOccupancy();
            if (area.getStatus() == ParkingAreaStatus.BLOCKED) {
                blockedSpaces = Math.max(0, totalSpaces - occupiedSpaces);
                availableSpaces = 0;
            } else {
                availableSpaces = Math.max(0, totalSpaces - occupiedSpaces);
            }
        } else {
            totalSpaces = (int) slotRepository.countByAreaId(area.getId());
            occupiedSpaces = (int) slotRepository.countByAreaIdAndStatus(area.getId(), ParkingSlotStatus.OCCUPIED);
            heldSpaces = (int) slotRepository.countByAreaIdAndStatus(area.getId(), ParkingSlotStatus.HELD);
            blockedSpaces = (int) slotRepository.countByAreaIdAndStatus(area.getId(), ParkingSlotStatus.BLOCKED);
            if (area.getStatus() == ParkingAreaStatus.BLOCKED) {
                // If the entire area is blocked, all non-occupied slots are practically blocked
                int normalAvailable = (int) slotRepository.countByAreaIdAndStatus(area.getId(), ParkingSlotStatus.AVAILABLE);
                blockedSpaces += normalAvailable;
                availableSpaces = 0;
            } else {
                availableSpaces = (int) slotRepository.countByAreaIdAndStatus(area.getId(), ParkingSlotStatus.AVAILABLE);
            }
        }

        double utilizationPercentage = totalSpaces > 0
                ? Math.round(((double) occupiedSpaces / totalSpaces) * 1000.0) / 10.0
                : 0.0;

        return new ParkingAreaResponse(
                area.getId(),
                area.getName(),
                area.getAreaType(),
                area.getMaxCapacity(),
                occupiedSpaces,
                availableSpaces,
                area.getStatus(),
                area.isSupportsEv(),
                featureNames,
                utilizationPercentage,
                totalSpaces,
                occupiedSpaces,
                heldSpaces,
                blockedSpaces
        );
    }
}
