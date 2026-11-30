package com.parkassist.pricing.repository;

import com.parkassist.parking.entity.VehicleCategory;
import com.parkassist.pricing.entity.PricingRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PricingRuleRepository extends JpaRepository<PricingRule, UUID> {

    List<PricingRule> findAllByFacilityId(UUID facilityId);

    Optional<PricingRule> findByIdAndFacilityId(UUID id, UUID facilityId);

    Optional<PricingRule> findFirstByFacilityIdAndAreaIdAndVehicleCategoryAndElectricVehicleAndActiveTrue(UUID facilityId, UUID areaId, VehicleCategory category, boolean electricVehicle);

    Optional<PricingRule> findFirstByFacilityIdAndAreaIsNullAndVehicleCategoryAndElectricVehicleAndActiveTrue(UUID facilityId, VehicleCategory category, boolean electricVehicle);

    boolean existsByFacilityIdAndAreaIdAndVehicleCategoryAndElectricVehicleAndActiveTrue(UUID facilityId, UUID areaId, VehicleCategory category, boolean electricVehicle);

    boolean existsByFacilityIdAndAreaIsNullAndVehicleCategoryAndElectricVehicleAndActiveTrue(UUID facilityId, VehicleCategory category, boolean electricVehicle);
}
