package com.parkassist.auth.dto;

public record OnboardingStatusResponse(
        boolean initialSetupRequired,
        long existingFacilitiesCount
) {
}
