package com.parkassist.reporting.dto;

import java.math.BigDecimal;

public record FacilitySummaryResponse(
        int configuredCapacity,
        int occupiedCapacity,
        int availableCapacity,
        int heldSlots,
        int blockedSlots,
        long entriesToday,
        long exitsToday,
        BigDecimal revenueToday,
        double utilizationPercentage
) {
    public FacilitySummaryResponse(
            int configuredCapacity,
            int occupiedCapacity,
            int availableCapacity,
            int heldSlots,
            int blockedSlots,
            long entriesToday,
            long exitsToday,
            BigDecimal revenueToday
    ) {
        this(
                configuredCapacity,
                occupiedCapacity,
                availableCapacity,
                heldSlots,
                blockedSlots,
                entriesToday,
                exitsToday,
                revenueToday,
                configuredCapacity > 0 ? Math.round(((double) occupiedCapacity / configuredCapacity) * 1000.0) / 10.0 : 0.0
        );
    }
}
