package com.parkassist.pricing.dto;

import com.parkassist.parking.entity.VehicleCategory;
import com.parkassist.pricing.entity.PaymentTiming;
import com.parkassist.pricing.entity.PricingModel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record PricingRuleRequest(
        UUID areaId,
        @NotNull VehicleCategory vehicleCategory,
        boolean supportsEv,
        @NotNull PricingModel pricingModel,
        @DecimalMin(value = "0.0", inclusive = false) BigDecimal baseRate,
        @DecimalMin(value = "0.0", inclusive = false) BigDecimal hourlyRate,
        @NotNull PaymentTiming paymentTiming,
        @Valid List<PricingSlabRequest> slabs
) {
}
