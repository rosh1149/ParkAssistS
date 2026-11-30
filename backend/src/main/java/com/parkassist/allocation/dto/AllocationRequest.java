package com.parkassist.allocation.dto;

import com.parkassist.parking.entity.RequirementPreference;
import com.parkassist.parking.entity.VehicleCategory;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AllocationRequest(
        @NotNull VehicleCategory vehicleCategory,
        boolean electric,
        @NotNull RequirementPreference preference,
        UUID requestedFeatureId,
        Integer expectedDurationMinutes
) {
    /** JSON binding always uses this canonical constructor. */
    @com.fasterxml.jackson.annotation.JsonCreator
    public AllocationRequest {
    }

    public AllocationRequest(VehicleCategory vehicleCategory, boolean electric, RequirementPreference preference, UUID requestedFeatureId) {
        this(vehicleCategory, electric, preference, requestedFeatureId, null);
    }
}
