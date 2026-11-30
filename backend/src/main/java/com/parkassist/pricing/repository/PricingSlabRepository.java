package com.parkassist.pricing.repository;

import com.parkassist.pricing.entity.PricingSlab;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PricingSlabRepository extends JpaRepository<PricingSlab, UUID> {

    List<PricingSlab> findAllByPricingRuleIdOrderByMinDurationMinutesAsc(UUID pricingRuleId);

    void deleteAllByPricingRuleId(UUID pricingRuleId);
}
