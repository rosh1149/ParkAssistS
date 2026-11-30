package com.parkassist.auth.dto;

import com.parkassist.auth.entity.UserRole;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

public record AuthenticatedUser(UUID userId, UUID facilityId, UserRole role) {

    public static AuthenticatedUser from(Jwt jwt) {
        return new AuthenticatedUser(
                UUID.fromString(jwt.getClaimAsString("userId")),
                UUID.fromString(jwt.getClaimAsString("facilityId")),
                UserRole.valueOf(jwt.getClaimAsString("role")));
    }
}
