package com.parkassist.pricing.service;

import com.parkassist.pricing.entity.PricingRule;
import com.parkassist.pricing.entity.PricingSlab;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

@Component
public class FlatPricingStrategy implements PricingStrategy {
    @Override
    public BigDecimal calculate(PricingRule rule, List<PricingSlab> slabs, Duration duration) {
        return rule.getBaseRate();
    }
}
