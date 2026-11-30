package com.parkassist.pricing.service;

import com.parkassist.common.exception.BusinessRuleException;
import com.parkassist.pricing.entity.PricingRule;
import com.parkassist.pricing.entity.PricingSlab;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

@Component
public class SlabPricingStrategy implements PricingStrategy {
    @Override
    public BigDecimal calculate(PricingRule rule, List<PricingSlab> slabs, Duration duration) {
        long minutes = Math.max(1, (duration.getSeconds() + 59) / 60);
        return slabs.stream()
                .filter(slab -> minutes > slab.getMinDurationMinutes()
                        && (slab.getMaxDurationMinutes() == null || minutes <= slab.getMaxDurationMinutes()))
                .findFirst()
                .map(PricingSlab::getAmount)
                .orElseThrow(() -> new BusinessRuleException("No pricing slab covers the parking duration"));
    }
}
