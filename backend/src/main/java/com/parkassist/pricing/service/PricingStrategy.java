package com.parkassist.pricing.service;

import com.parkassist.pricing.entity.PricingRule;
import com.parkassist.pricing.entity.PricingSlab;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

public interface PricingStrategy {
    BigDecimal calculate(PricingRule rule, List<PricingSlab> slabs, Duration duration);
}
