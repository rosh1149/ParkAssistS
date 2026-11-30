package com.parkassist.auth.dto;

import java.util.UUID;

public record RegisterFacilityAdminResponse(
        UUID facilityId,
        UUID adminUserId,
        String facilityName,
        String username
) {
}