package com.parkassist.parking.service;

import com.parkassist.audit.entity.AuditActionType;
import com.parkassist.audit.service.AuditService;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.common.exception.BusinessRuleException;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.parking.dto.BatchCreateSlotsResponse;
import com.parkassist.parking.dto.GenerateSlotsRequest;
import com.parkassist.parking.dto.ParkingSlotRequest;
import com.parkassist.parking.dto.ParkingSlotResponse;
import com.parkassist.parking.dto.SlotStatusHistoryResponse;
import com.parkassist.parking.entity.ParkingArea;
import com.parkassist.parking.entity.ParkingFeature;
import com.parkassist.parking.entity.ParkingSlot;
import com.parkassist.parking.entity.ParkingSlotStatus;
import com.parkassist.parking.entity.ParkingSlotStatusHistory;
import com.parkassist.parking.repository.ParkingAreaRepository;
import com.parkassist.parking.repository.ParkingFeatureRepository;
import com.parkassist.parking.repository.ParkingSlotRepository;
import com.parkassist.parking.repository.ParkingSlotStatusHistoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ParkingSlotService {

    private final ParkingSlotRepository slotRepository;
    private final ParkingAreaRepository areaRepository;
    private final ParkingFeatureRepository featureRepository;
    private final ParkingSlotStatusHistoryRepository historyRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final com.parkassist.realtime.service.LiveAvailabilityPublisher livePublisher;

    public ParkingSlotService(
            ParkingSlotRepository slotRepository,
            ParkingAreaRepository areaRepository,
            ParkingFeatureRepository featureRepository,
            ParkingSlotStatusHistoryRepository historyRepository,
            UserRepository userRepository,
            AuditService auditService,
            com.parkassist.realtime.service.LiveAvailabilityPublisher livePublisher
    ) {
        this.slotRepository = slotRepository;
        this.areaRepository = areaRepository;
        this.featureRepository = featureRepository;
        this.historyRepository = historyRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.livePublisher = livePublisher;
    }

    @Transactional
    public ParkingSlotResponse create(UUID facilityId, ParkingSlotRequest request) {
        ParkingArea area = areaRepository.findByIdAndFacilityId(request.areaId(), facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking area not found"));
        if (area.getAreaType().name().equals("CAPACITY_BASED")) {
            throw new BusinessRuleException("Capacity-based areas cannot contain parking slots");
        }

        String slotNumber = request.slotNumber() != null ? request.slotNumber().trim() : "";
        if (slotNumber.isEmpty()) {
            throw new BusinessRuleException("Slot number is required");
        }

        if (slotRepository.existsByAreaIdAndSlotNumberIgnoreCase(area.getId(), slotNumber)) {
            throw new BusinessRuleException("DUPLICATE_SLOT_NUMBER", "Slot number '" + slotNumber + "' already exists in area '" + area.getName() + "'");
        }

        ParkingSlot slot = new ParkingSlot(area, slotNumber);
        slot.setSupportsEv(request.supportsEv());
        slot.setSupportedCategories(request.supportedCategories() == null ? Set.of() : request.supportedCategories());
        slot.getFeatures().addAll(loadFeatures(facilityId, request.featureIds()));
        ParkingSlot saved = slotRepository.save(slot);

        historyRepository.save(new ParkingSlotStatusHistory(
                saved, null, ParkingSlotStatus.AVAILABLE, "Initial slot creation", null
        ));

        return response(saved);
    }

    @Transactional
    public BatchCreateSlotsResponse generateSlots(UUID facilityId, UUID userId, GenerateSlotsRequest request) {
        ParkingArea area = areaRepository.findByIdAndFacilityId(request.areaId(), facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking area not found"));
        if (area.getAreaType().name().equals("CAPACITY_BASED")) {
            throw new BusinessRuleException("Capacity-based areas cannot contain parking slots");
        }

        User actor = userId != null ? userRepository.findByIdAndFacilityId(userId, facilityId).orElse(null) : null;
        Set<ParkingFeature> features = loadFeatures(facilityId, request.featureIds());

        List<ParkingSlot> createdSlots = new ArrayList<>();
        String rawPrefix = request.prefix() != null ? request.prefix().trim() : "S-";
        boolean hasSeparator = rawPrefix.endsWith("-") || rawPrefix.endsWith("_");
        String prefix = hasSeparator ? rawPrefix : rawPrefix + "-";

        for (int i = request.startNumber(); i < request.startNumber() + request.count(); i++) {
            String numStr = i < 10 ? "0" + i : String.valueOf(i);
            String slotNumber = prefix + numStr;

            if (slotRepository.existsByAreaIdAndSlotNumberIgnoreCase(area.getId(), slotNumber)) {
                throw new BusinessRuleException("DUPLICATE_SLOT_NUMBER",
                        "Cannot generate slots: slot number '" + slotNumber + "' already exists in area '" + area.getName() + "'");
            }

            ParkingSlot slot = new ParkingSlot(area, slotNumber);
            slot.setSupportsEv(request.supportsEv());
            slot.setSupportedCategories(request.supportedCategories() == null ? Set.of() : request.supportedCategories());
            slot.getFeatures().addAll(features);
            ParkingSlot saved = slotRepository.save(slot);

            historyRepository.save(new ParkingSlotStatusHistory(
                    saved, null, ParkingSlotStatus.AVAILABLE, "Batch generated slot", actor
            ));
            createdSlots.add(saved);
        }

        livePublisher.publishAvailabilitySnapshot(facilityId);

        return new BatchCreateSlotsResponse(
                createdSlots.size(),
                createdSlots.stream().map(this::response).toList()
        );
    }

    @Transactional(readOnly = true)
    public List<ParkingSlotResponse> list(UUID facilityId, UUID areaId, ParkingSlotStatus status) {
        List<ParkingSlot> slots = areaId == null
                ? status == null ? slotRepository.findAllByAreaFacilityId(facilityId)
                : slotRepository.findAllByAreaFacilityIdAndStatus(facilityId, status)
                : slotRepository.findAllByAreaFacilityIdAndAreaId(facilityId, areaId);
        return slots.stream().filter(slot -> status == null || slot.getStatus() == status).map(this::response).toList();
    }

    @Transactional
    public ParkingSlotResponse setStatus(UUID facilityId, UUID userId, UUID slotId, ParkingSlotStatus status) {
        return setStatus(facilityId, userId, slotId, status, null);
    }

    @Transactional
    public ParkingSlotResponse setStatus(UUID facilityId, UUID userId, UUID slotId, ParkingSlotStatus status, String reason) {
        ParkingSlot slot = slotRepository.findByIdAndAreaFacilityId(slotId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking slot not found"));
        if (status != ParkingSlotStatus.AVAILABLE && status != ParkingSlotStatus.BLOCKED) {
            throw new BusinessRuleException("Admin may only set slots to AVAILABLE or BLOCKED");
        }
        if (slot.getStatus() == ParkingSlotStatus.HELD || slot.getStatus() == ParkingSlotStatus.OCCUPIED) {
            throw new BusinessRuleException("Held or occupied slots cannot be changed by configuration APIs");
        }

        ParkingSlotStatus previousStatus = slot.getStatus();
        slot.setStatus(status);

        if (status == ParkingSlotStatus.BLOCKED) {
            slot.setBlockedReason(reason != null && !reason.isBlank() ? reason.trim() : "Blocked by administrator");
        } else {
            slot.setBlockedReason(null);
        }

        var actor = userRepository.findByIdAndFacilityId(userId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Executing user not found"));

        historyRepository.save(new ParkingSlotStatusHistory(
                slot, previousStatus, status, slot.getBlockedReason(), actor
        ));

        auditService.record(
                slot.getArea().getFacility(),
                actor,
                status == ParkingSlotStatus.BLOCKED ? AuditActionType.SLOT_BLOCKED : AuditActionType.STATUS_CHANGED,
                slot,
                slot,
                "Parking slot " + slot.getSlotNumber() + " status changed to " + status +
                        (slot.getBlockedReason() != null ? " (Reason: " + slot.getBlockedReason() + ")" : "")
        );

        livePublisher.publishSlotStatusChanged(facilityId, slot.getId(), slot.getSlotNumber(),
                slot.getArea().getId(), slot.getStatus().name(), slot.getBlockedReason());
        livePublisher.publishAvailabilitySnapshot(facilityId);

        return response(slot);
    }

    @Transactional(readOnly = true)
    public List<SlotStatusHistoryResponse> getHistory(UUID facilityId, UUID slotId) {
        slotRepository.findByIdAndAreaFacilityId(slotId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking slot not found"));

        return historyRepository.findAllBySlotIdOrderByChangedAtDesc(slotId).stream()
                .map(h -> new SlotStatusHistoryResponse(
                        h.getId(),
                        slotId,
                        h.getPreviousStatus(),
                        h.getNewStatus(),
                        h.getReason(),
                        h.getChangedBy() != null ? h.getChangedBy().getUsername() : "System",
                        h.getChangedAt()
                ))
                .toList();
    }

    private Set<ParkingFeature> loadFeatures(UUID facilityId, Set<UUID> featureIds) {
        if (featureIds == null || featureIds.isEmpty()) return Set.of();
        Set<ParkingFeature> features = featureRepository.findAllByIdInAndFacilityId(featureIds, facilityId).stream().collect(Collectors.toSet());
        if (features.size() != featureIds.size()) throw new ResourceNotFoundException("One or more parking features were not found");
        return features;
    }

    private ParkingSlotResponse response(ParkingSlot slot) {
        Set<String> names = slot.getFeatures().stream().map(ParkingFeature::getFeatureName).collect(Collectors.toSet());
        return new ParkingSlotResponse(
                slot.getId(),
                slot.getArea().getId(),
                slot.getSlotNumber(),
                slot.getStatus(),
                slot.getHeldUntil(),
                slot.isSupportsEv(),
                names,
                slot.getBlockedReason()
        );
    }
}
