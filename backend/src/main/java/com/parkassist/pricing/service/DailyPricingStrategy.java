package com.parkassist.pricing.service;

import com.parkassist.pricing.entity.PricingRule;
import com.parkassist.pricing.entity.PricingSlab;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.List;

@Component
public class DailyPricingStrategy implements PricingStrategy {
    @Override
    public BigDecimal calculate(PricingRule rule, List<PricingSlab> slabs, Duration duration) {
        long billedDays = Math.max(1, (duration.getSeconds() + 86_399) / 86_400);
        return rule.getBaseRate().multiply(BigDecimal.valueOf(billedDays)).setScale(2, RoundingMode.HALF_UP);
    }
}
