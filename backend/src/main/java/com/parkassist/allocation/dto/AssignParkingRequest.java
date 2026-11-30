package com.parkassist.allocation.dto;

import com.parkassist.parking.entity.RequirementPreference;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AssignParkingRequest(
        @NotNull UUID vehicleId,
        @NotNull UUID areaId,
        UUID slotId,
        UUID recommendedAreaId,
        UUID recommendedSlotId,
        @NotNull RequirementPreference preference,
        UUID requestedFeatureId
) {
}
