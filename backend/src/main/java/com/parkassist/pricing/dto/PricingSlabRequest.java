package com.parkassist.pricing.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record PricingSlabRequest(@Min(0) int minDurationMinutes, @Positive Integer maxDurationMinutes, @DecimalMin(value = "0.0", inclusive = false) BigDecimal amount) {
}
