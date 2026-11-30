package com.parkassist.parking.dto;

import com.parkassist.parking.entity.VehicleCategory;

import java.util.UUID;

public record VehicleResponse(UUID id, VehicleCategory vehicleCategory, boolean electric, String licensePlate) {
}
