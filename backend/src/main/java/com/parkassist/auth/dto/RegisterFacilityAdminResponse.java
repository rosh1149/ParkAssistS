package com.parkassist.auth.dto;

import java.util.UUID;

/**
 * Result of a registration. {@code status} is ACTIVE when the facility and administrator were created, or
 * PENDING_APPROVAL when the request waits for a Super Admin (no facility or account exists yet).
 */
public record RegisterFacilityAdminResponse(
        UUID facilityId,
        UUID adminUserId,
        String facilityName,
        String username,
        String status,
        UUID requestId,
        String message
) {
    public RegisterFacilityAdminResponse(UUID facilityId, UUID adminUserId, String facilityName, String username) {
        this(facilityId, adminUserId, facilityName, username, "ACTIVE", null, "Facility registered. You can sign in now.");
    }
}
