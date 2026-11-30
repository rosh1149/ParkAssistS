package com.parkassist.parking.dto;

import com.parkassist.parking.entity.ParkingAreaType;
import com.parkassist.parking.entity.ParkingAreaStatus;
import com.parkassist.parking.entity.VehicleCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.Set;
import java.util.UUID;

public record ParkingAreaRequest(
        @NotBlank @Size(max = 150) String name,
        @NotNull ParkingAreaType areaType,
        @Positive Integer maxCapacity,
        boolean supportsEv,
        Set<VehicleCategory> supportedCategories,
        Set<UUID> featureIds,
        ParkingAreaStatus status
) {
}
