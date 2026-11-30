package com.parkassist.parking.dto;

import com.parkassist.parking.entity.VehicleCategory;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Set;
import java.util.UUID;

public record GenerateSlotsRequest(
        @NotNull UUID areaId,
        @NotBlank @Size(max = 20) String prefix,
        @Min(1) @Max(500) int count,
        @Min(1) int startNumber,
        boolean supportsEv,
        Set<VehicleCategory> supportedCategories,
        Set<UUID> featureIds
) {
}
