package com.parkassist.auth.dto;

import com.parkassist.auth.entity.UserRole;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

/**
 * Facility-scoped caller identity taken from the signed access token. The facility in the token has already been
 * verified against the user's assignments for this request (see FacilityAccessService).
 */
public record AuthenticatedUser(UUID userId, UUID facilityId, UserRole role) {
    public static AuthenticatedUser from(Jwt jwt) {
        String facility = jwt.getClaimAsString("facilityId");
        if (facility == null || facility.isBlank()) {
            throw new AccessDeniedException("This operation requires a facility account.");
        }
        return new AuthenticatedUser(
                UUID.fromString(jwt.getClaimAsString("userId")),
                UUID.fromString(facility),
                UserRole.valueOf(jwt.getClaimAsString("role")));
    }
}
