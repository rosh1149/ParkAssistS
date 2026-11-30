package com.parkassist.parking.dto;

import com.parkassist.parking.entity.VehicleCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Set;
import java.util.UUID;

public record ParkingSlotRequest(
        @NotNull UUID areaId,
        @NotBlank @Size(max = 40) String slotNumber,
        boolean supportsEv,
        Set<VehicleCategory> supportedCategories,
        Set<UUID> featureIds
) {
}
