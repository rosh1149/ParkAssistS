package com.parkassist.pricing.dto;

import com.parkassist.parking.entity.VehicleCategory;
import com.parkassist.pricing.entity.PaymentTiming;
import com.parkassist.pricing.entity.PricingModel;

import java.math.BigDecimal;
import java.util.UUID;

public record PricingRuleResponse(UUID id, UUID areaId, VehicleCategory vehicleCategory, boolean supportsEv, PricingModel pricingModel, BigDecimal baseRate, BigDecimal hourlyRate, PaymentTiming paymentTiming, boolean active) {
}
