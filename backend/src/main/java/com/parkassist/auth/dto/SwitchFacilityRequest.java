package com.parkassist.auth.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record SwitchFacilityRequest(@NotNull UUID facilityId) {
}
