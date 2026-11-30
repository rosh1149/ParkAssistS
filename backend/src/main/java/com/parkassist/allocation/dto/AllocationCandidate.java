package com.parkassist.allocation.dto;

import com.parkassist.pricing.entity.PaymentTiming;

import java.math.BigDecimal;
import java.util.UUID;

public record AllocationCandidate(
        UUID areaId,
        UUID slotId,
        String areaName,
        String slotNumber,
        BigDecimal estimatedPrice,
        String reason,
        PaymentTiming paymentTiming
) {
    public AllocationCandidate(UUID areaId, UUID slotId, String areaName, String slotNumber, BigDecimal estimatedPrice, String reason) {
        this(areaId, slotId, areaName, slotNumber, estimatedPrice, reason, null);
    }
}
