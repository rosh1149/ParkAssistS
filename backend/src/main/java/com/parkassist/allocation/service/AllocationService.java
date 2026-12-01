package com.parkassist.allocation.service;

import com.parkassist.allocation.dto.AllocationCandidate;
import com.parkassist.allocation.dto.AllocationRequest;
import com.parkassist.allocation.dto.AllocationResponse;
import com.parkassist.common.exception.BusinessRuleException;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.parking.entity.ParkingArea;
import com.parkassist.parking.entity.ParkingAreaStatus;
import com.parkassist.parking.entity.ParkingAreaType;
import com.parkassist.parking.entity.ParkingFeature;
import com.parkassist.parking.entity.ParkingSlot;
import com.parkassist.parking.entity.ParkingSlotStatus;
import com.parkassist.parking.entity.RequirementPreference;
import com.parkassist.parking.entity.VehicleCategory;
import com.parkassist.parking.repository.ParkingAreaRepository;
import com.parkassist.parking.repository.ParkingFeatureRepository;
import com.parkassist.parking.repository.ParkingSlotRepository;
import com.parkassist.pricing.entity.PaymentTiming;
import com.parkassist.pricing.service.PricingService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Greedy Best-Fit Slot Allocation Service.
 *
 * Priorities:
 * 1. Mandatory compatibility: Vehicle category, EV requirement, and availability (unblocked, AVAILABLE).
 * 2. Customer preference: Lowest price, covered parking, proximity to elevators or other requested features.
 * 3. Tie-breaker: Area name and slot number (predictable and deterministic).
 */
@Service
public class AllocationService {

    private final ParkingAreaRepository areaRepository;
    private final ParkingSlotRepository slotRepository;
    private final ParkingFeatureRepository featureRepository;
    private final PricingService pricingService;

    public AllocationService(ParkingAreaRepository areaRepository, ParkingSlotRepository slotRepository,
                             ParkingFeatureRepository featureRepository, PricingService pricingService) {
        this.areaRepository = areaRepository;
        this.slotRepository = slotRepository;
        this.featureRepository = featureRepository;
        this.pricingService = pricingService;
    }

    @Transactional(readOnly = true)
    public AllocationResponse recommend(UUID facilityId, AllocationRequest request) {
        validatePreference(request);
        ParkingFeature requiredFeature = request.preference() == RequirementPreference.FEATURE
                ? featureRepository.findByIdAndFacilityId(request.requestedFeatureId(), facilityId)
                        .orElseThrow(() -> new ResourceNotFoundException("Requested feature not found"))
                : null;

        // 1. Mandatory compatibility filtering & candidate collection
        List<CandidateMatch> compatible = new ArrayList<>();
        for (ParkingArea area : areaRepository.findAllByFacilityId(facilityId)) {
            if (area.getStatus() == ParkingAreaStatus.BLOCKED) continue;
            if (area.getAreaType() == ParkingAreaType.CAPACITY_BASED) {
                addCapacityCandidate(facilityId, request, requiredFeature, area, compatible);
            } else {
                addSlotCandidates(facilityId, request, requiredFeature, area, compatible);
            }
        }

        // If no slot satisfies mandatory compatibility, reject without assigning incompatible slot
        if (compatible.isEmpty()) {
            return new AllocationResponse(null, List.of(), "No compatible parking location is currently available.");
        }

        // 2. Preference-based ranking with predictable tie-breakers (Area Name ASC, Slot Number ASC)
        Comparator<CandidateMatch> comparator;
        if (request.preference() == RequirementPreference.LOWEST_PRICE) {
            comparator = Comparator.comparing(CandidateMatch::price, Comparator.nullsLast(BigDecimal::compareTo))
                    .thenComparing(Comparator.comparingInt(CandidateMatch::featureCount).reversed())
                    .thenComparing(match -> match.candidate().areaName())
                    .thenComparing(match -> match.candidate().slotNumber() == null ? "" : match.candidate().slotNumber());
        } else if (request.preference() == RequirementPreference.FEATURE) {
            comparator = Comparator.comparing(CandidateMatch::featureMatched).reversed()
                    .thenComparing(CandidateMatch::price, Comparator.nullsLast(BigDecimal::compareTo))
                    .thenComparing(Comparator.comparingInt(CandidateMatch::featureCount).reversed())
                    .thenComparing(match -> match.candidate().areaName())
                    .thenComparing(match -> match.candidate().slotNumber() == null ? "" : match.candidate().slotNumber());
        } else {
            // RequirementPreference.ANY: prefer spaces with beneficial features, then lowest price, then tie-breaker
            comparator = Comparator.comparingInt(CandidateMatch::featureCount).reversed()
                    .thenComparing(CandidateMatch::price, Comparator.nullsLast(BigDecimal::compareTo))
                    .thenComparing(match -> match.candidate().areaName())
                    .thenComparing(match -> match.candidate().slotNumber() == null ? "" : match.candidate().slotNumber());
        }

        compatible.sort(comparator);

        // If customer specifically insisted on FEATURE and no location has that feature:
        if (request.preference() == RequirementPreference.FEATURE && !compatible.getFirst().featureMatched()) {
            return new AllocationResponse(null, compatible.stream().map(CandidateMatch::candidate).toList(),
                    "No location has the requested feature; compatible alternatives are available.");
        }

        AllocationCandidate recommendation = compatible.getFirst().candidate();
        List<AllocationCandidate> alternatives = compatible.stream().skip(1).map(CandidateMatch::candidate).toList();
        return new AllocationResponse(recommendation, alternatives, recommendation.reason());
    }

    private void validatePreference(AllocationRequest request) {
        if ((request.preference() == RequirementPreference.FEATURE) != (request.requestedFeatureId() != null)) {
            throw new BusinessRuleException("A requested feature is required only for FEATURE preference");
        }
    }

    private void addCapacityCandidate(UUID facilityId, AllocationRequest request, ParkingFeature requiredFeature,
                                      ParkingArea area, List<CandidateMatch> compatible) {
        // Mandatory check 1: Capacity available
        if (area.getMaxCapacity() == null || area.getCurrentOccupancy() >= area.getMaxCapacity()) return;
        // Mandatory check 2: Vehicle category supported
        if (!area.getSupportedCategories().contains(request.vehicleCategory())) return;
        // Mandatory check 3: EV requirement
        if (request.electric() && !area.isSupportsEv()) return;

        boolean hasFeature = requiredFeature == null || (area.getFeatures() != null && area.getFeatures().contains(requiredFeature));
        int featureCount = area.getFeatures() != null ? area.getFeatures().size() : 0;
        PaymentTiming paymentTiming = getPaymentTiming(facilityId, area.getId(), request);
        BigDecimal price = getPrice(facilityId, area.getId(), request, paymentTiming);
        compatible.add(match(area, null, request.vehicleCategory(), request.electric(), hasFeature, price, request.preference(), paymentTiming, featureCount));
    }

    private void addSlotCandidates(UUID facilityId, AllocationRequest request, ParkingFeature requiredFeature,
                                   ParkingArea area, List<CandidateMatch> compatible) {
        // Use indexed status query
        for (ParkingSlot slot : slotRepository.findAllByAreaFacilityIdAndAreaId(facilityId, area.getId())) {
            // Mandatory check 1: Status must be AVAILABLE
            if (slot.getStatus() != ParkingSlotStatus.AVAILABLE) continue;

            // Mandatory check 2: Category compatibility (slot or area level)
            boolean categorySupported = slot.getSupportedCategories().contains(request.vehicleCategory())
                    || area.getSupportedCategories().contains(request.vehicleCategory());
            if (!categorySupported) continue;

            // Mandatory check 3: EV compatibility (if customer vehicle is EV, slot or area must support EV)
            if (request.electric() && !slot.isSupportsEv() && !area.isSupportsEv()) continue;

            boolean hasFeature = requiredFeature == null
                    || (slot.getFeatures() != null && slot.getFeatures().contains(requiredFeature))
                    || (area.getFeatures() != null && area.getFeatures().contains(requiredFeature));

            int featureCount = (slot.getFeatures() != null ? slot.getFeatures().size() : 0)
                    + (area.getFeatures() != null ? area.getFeatures().size() : 0);

            PaymentTiming paymentTiming = getPaymentTiming(facilityId, area.getId(), request);
            BigDecimal price = getPrice(facilityId, area.getId(), request, paymentTiming);
            compatible.add(match(area, slot, request.vehicleCategory(), request.electric(), hasFeature, price, request.preference(), paymentTiming, featureCount));
        }
    }

    private PaymentTiming getPaymentTiming(UUID facilityId, UUID areaId, AllocationRequest request) {
        try {
            return pricingService.findEffectiveRule(facilityId, areaId, request.vehicleCategory(), request.electric())
                    .map(com.parkassist.pricing.entity.PricingRule::getPaymentTiming)
                    .orElse(null);
        } catch (Exception exception) {
            return null;
        }
    }

    private BigDecimal getPrice(UUID facilityId, UUID areaId, AllocationRequest request, PaymentTiming paymentTiming) {
        if (request.preference() != RequirementPreference.LOWEST_PRICE && paymentTiming != PaymentTiming.PAY_AT_ENTRY) return null;
        try {
            // Without an expected duration, quote the minimum chargeable period: the same amount charged up front
            // for pay-at-entry rules, and the starting price for pay-at-exit rules.
            int durationMins = request.expectedDurationMinutes() != null && request.expectedDurationMinutes() > 0
                    ? request.expectedDurationMinutes() : 0;
            return pricingService.calculate(facilityId, areaId, request.vehicleCategory(), request.electric(), Duration.ofMinutes(durationMins));
        } catch (Exception exception) {
            return null;
        }
    }

    private CandidateMatch match(ParkingArea area, ParkingSlot slot, VehicleCategory category, boolean electric,
                                 boolean featureMatched, BigDecimal price, RequirementPreference preference,
                                 PaymentTiming paymentTiming, int featureCount) {
        String location = slot == null ? area.getName() : area.getName() + " - " + slot.getSlotNumber();
        List<String> reasons = new ArrayList<>();
        reasons.add(category.name().replace('_', ' ') + " compatible");
        if (electric) reasons.add("EV compatible");
        reasons.add("Available");
        if (preference == RequirementPreference.FEATURE && featureMatched) reasons.add("Requested feature available");
        if (preference == RequirementPreference.LOWEST_PRICE && price != null) reasons.add("Lowest applicable price");
        if (paymentTiming == PaymentTiming.PAY_AT_ENTRY) reasons.add("Pay at Entry");
        return new CandidateMatch(new AllocationCandidate(area.getId(), slot == null ? null : slot.getId(), area.getName(),
                slot == null ? null : slot.getSlotNumber(), price, String.join("; ", reasons), paymentTiming), price, featureMatched, featureCount);
    }

    private record CandidateMatch(AllocationCandidate candidate, BigDecimal price, boolean featureMatched, int featureCount) {
    }
}
