package com.parkassist.pricing.service;

import com.parkassist.pricing.entity.PricingRule;
import com.parkassist.pricing.entity.PricingSlab;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.List;

@Component
public class HourlyPricingStrategy implements PricingStrategy {
    @Override
    public BigDecimal calculate(PricingRule rule, List<PricingSlab> slabs, Duration duration) {
        long billedHours = Math.max(1, (duration.getSeconds() + 3599) / 3600);
        BigDecimal baseRate = rule.getBaseRate() != null ? rule.getBaseRate() : BigDecimal.ZERO;
        BigDecimal hourlyRate = rule.getHourlyRate() != null ? rule.getHourlyRate() : BigDecimal.ZERO;
        return baseRate.add(hourlyRate.multiply(BigDecimal.valueOf(billedHours))).setScale(2, RoundingMode.HALF_UP);
    }
}
