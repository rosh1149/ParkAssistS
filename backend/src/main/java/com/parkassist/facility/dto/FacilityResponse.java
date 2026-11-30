package com.parkassist.facility.dto;

import com.parkassist.facility.entity.FacilityType;

import java.time.Instant;
import java.util.UUID;

public record FacilityResponse(UUID id, String name, FacilityType facilityType, String address, int holdTimeoutSeconds, Instant createdAt) {
}
