package com.parkassist.parking.dto;

import com.parkassist.parking.entity.VehicleCategory;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateVehicleRequest(@NotNull VehicleCategory vehicleCategory, boolean electric, @Size(max = 20) String licensePlate) {
}
