package com.parkassist.pricing.service;

import com.parkassist.common.exception.BusinessRuleException;
import com.parkassist.common.exception.ConflictException;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.repository.FacilityRepository;
import com.parkassist.parking.entity.ParkingArea;
import com.parkassist.parking.entity.VehicleCategory;
import com.parkassist.parking.repository.ParkingAreaRepository;
import com.parkassist.pricing.dto.PricingRuleRequest;
import com.parkassist.pricing.dto.PricingRuleResponse;
import com.parkassist.pricing.dto.PricingSlabRequest;
import com.parkassist.pricing.entity.PricingModel;
import com.parkassist.pricing.entity.PricingRule;
import com.parkassist.pricing.entity.PricingSlab;
import com.parkassist.pricing.repository.PricingRuleRepository;
import com.parkassist.pricing.repository.PricingSlabRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class PricingService {

    private final PricingRuleRepository ruleRepository;
    private final PricingSlabRepository slabRepository;
    private final FacilityRepository facilityRepository;
    private final ParkingAreaRepository areaRepository;
    private final FlatPricingStrategy flatStrategy;
    private final HourlyPricingStrategy hourlyStrategy;
    private final DailyPricingStrategy dailyStrategy;
    private final SlabPricingStrategy slabStrategy;

    public PricingService(PricingRuleRepository ruleRepository, PricingSlabRepository slabRepository,
                          FacilityRepository facilityRepository, ParkingAreaRepository areaRepository,
                          FlatPricingStrategy flatStrategy, HourlyPricingStrategy hourlyStrategy,
                          DailyPricingStrategy dailyStrategy, SlabPricingStrategy slabStrategy) {
        this.ruleRepository = ruleRepository;
        this.slabRepository = slabRepository;
        this.facilityRepository = facilityRepository;
        this.areaRepository = areaRepository;
        this.flatStrategy = flatStrategy;
        this.hourlyStrategy = hourlyStrategy;
        this.dailyStrategy = dailyStrategy;
        this.slabStrategy = slabStrategy;
    }

    @Transactional
    public PricingRuleResponse create(UUID facilityId, PricingRuleRequest request) {
        validateRule(request);
        Facility facility = facilityRepository.findById(facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
        ParkingArea area = request.areaId() == null ? null : areaRepository.findByIdAndFacilityId(request.areaId(), facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking area not found"));
        boolean duplicate = area == null
                ? ruleRepository.existsByFacilityIdAndAreaIsNullAndVehicleCategoryAndElectricVehicleAndActiveTrue(facilityId, request.vehicleCategory(), request.supportsEv())
                : ruleRepository.existsByFacilityIdAndAreaIdAndVehicleCategoryAndElectricVehicleAndActiveTrue(facilityId, area.getId(), request.vehicleCategory(), request.supportsEv());
        if (duplicate) throw new ConflictException("An active pricing rule already exists for this scope and vehicle category");

        PricingRule rule = ruleRepository.save(new PricingRule(facility, area, request.vehicleCategory(), request.supportsEv(),
                request.pricingModel(), request.baseRate(), request.hourlyRate(), request.paymentTiming()));
        if (request.slabs() != null) {
            slabRepository.saveAll(request.slabs().stream().map(slab -> new PricingSlab(rule, slab.minDurationMinutes(), slab.maxDurationMinutes(), slab.amount())).toList());
        }
        return response(rule);
    }

    @Transactional(readOnly = true)
    public List<PricingRuleResponse> list(UUID facilityId) {
        return ruleRepository.findAllByFacilityId(facilityId).stream().map(this::response).toList();
    }

    @Transactional
    public PricingRuleResponse update(UUID facilityId, UUID ruleId, PricingRuleRequest request) {
        PricingRule rule = ruleRepository.findByIdAndFacilityId(ruleId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Pricing rule not found"));
        validateRule(request);
        UUID existingAreaId = rule.getArea() == null ? null : rule.getArea().getId();
        if (!java.util.Objects.equals(existingAreaId, request.areaId())
                || rule.getVehicleCategory() != request.vehicleCategory()
                || rule.isElectricVehicle() != request.supportsEv()) {
            throw new BusinessRuleException("Pricing rule scope and vehicle category cannot be changed");
        }
        rule.configure(request.pricingModel(), request.baseRate(), request.hourlyRate(), request.paymentTiming());
        slabRepository.deleteAllByPricingRuleId(ruleId);
        if (request.slabs() != null) {
            slabRepository.saveAll(request.slabs().stream().map(slab -> new PricingSlab(rule, slab.minDurationMinutes(), slab.maxDurationMinutes(), slab.amount())).toList());
        }
        return response(rule);
    }

    @Transactional(readOnly = true)
    public BigDecimal calculate(UUID facilityId, UUID areaId, VehicleCategory category, boolean electric, Duration duration) {
        if (duration.isNegative()) throw new BusinessRuleException("Parking duration cannot be negative");
        PricingRule rule = effectiveRule(facilityId, areaId, category, electric);
        List<PricingSlab> slabs = rule.getPricingModel() == PricingModel.SLAB
                ? slabRepository.findAllByPricingRuleIdOrderByMinDurationMinutesAsc(rule.getId()) : List.of();
        return strategy(rule.getPricingModel()).calculate(rule, slabs, duration);
    }

    @Transactional(readOnly = true)
    public Optional<PricingRule> findEffectiveRule(UUID facilityId, UUID areaId, VehicleCategory category, boolean electric) {
        if (areaId != null) {
            if (areaRepository.findByIdAndFacilityId(areaId, facilityId).isEmpty()) {
                return Optional.empty();
            }
            var areaRule = ruleRepository.findFirstByFacilityIdAndAreaIdAndVehicleCategoryAndElectricVehicleAndActiveTrue(facilityId, areaId, category, electric);
            if (areaRule.isPresent()) return areaRule;
        }
        return ruleRepository.findFirstByFacilityIdAndAreaIsNullAndVehicleCategoryAndElectricVehicleAndActiveTrue(facilityId, category, electric);
    }

    @Transactional(readOnly = true)
    public PricingRule effectiveRule(UUID facilityId, UUID areaId, VehicleCategory category, boolean electric) {
        return findEffectiveRule(facilityId, areaId, category, electric)
                .orElseThrow(() -> new ResourceNotFoundException("No active pricing rule applies to this vehicle and area"));
    }

    private void validateRule(PricingRuleRequest request) {
        if (request.baseRate() == null || request.baseRate().signum() <= 0) throw new BusinessRuleException("Base rate must be positive");
        if (request.pricingModel() == PricingModel.HOURLY && (request.hourlyRate() == null || request.hourlyRate().signum() <= 0)) {
            throw new BusinessRuleException("Hourly pricing requires a positive hourly rate");
        }
        List<PricingSlabRequest> slabs = request.slabs() == null ? List.of() : request.slabs().stream()
                .sorted(Comparator.comparingInt(PricingSlabRequest::minDurationMinutes)).toList();
        if (request.pricingModel() != PricingModel.SLAB && !slabs.isEmpty()) throw new BusinessRuleException("Only slab pricing may include slabs");
        if (request.pricingModel() == PricingModel.SLAB) validateSlabs(slabs);
    }

    private void validateSlabs(List<PricingSlabRequest> slabs) {
        if (slabs.isEmpty() || slabs.get(0).minDurationMinutes() != 0 || slabs.get(slabs.size() - 1).maxDurationMinutes() != null) {
            throw new BusinessRuleException("Slabs must start at zero minutes and end with an open-ended range");
        }
        for (int index = 0; index < slabs.size(); index++) {
            PricingSlabRequest slab = slabs.get(index);
            if (slab.maxDurationMinutes() != null && slab.minDurationMinutes() >= slab.maxDurationMinutes()) {
                throw new BusinessRuleException("Each slab minimum must be less than its maximum");
            }
            if (slab.amount() == null || slab.amount().signum() <= 0) throw new BusinessRuleException("Slab amounts must be positive");
            if (index > 0) {
                PricingSlabRequest previous = slabs.get(index - 1);
                if (previous.maxDurationMinutes() == null || previous.maxDurationMinutes() != slab.minDurationMinutes()) {
                    throw new BusinessRuleException("Slabs must be contiguous and non-overlapping");
                }
            }
        }
    }

    private PricingStrategy strategy(PricingModel model) {
        return switch (model) {
            case FLAT -> flatStrategy;
            case HOURLY -> hourlyStrategy;
            case DAILY -> dailyStrategy;
            case SLAB -> slabStrategy;
        };
    }

    private PricingRuleResponse response(PricingRule rule) {
        return new PricingRuleResponse(rule.getId(), rule.getArea() == null ? null : rule.getArea().getId(),
                rule.getVehicleCategory(), rule.isElectricVehicle(), rule.getPricingModel(), rule.getBaseRate(),
                rule.getHourlyRate(), rule.getPaymentTiming(), rule.isActive());
    }
}
