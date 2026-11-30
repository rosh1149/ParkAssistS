package com.parkassist.parking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ParkingFeatureRequest(@NotBlank @Size(max = 80) String featureName) {
}
