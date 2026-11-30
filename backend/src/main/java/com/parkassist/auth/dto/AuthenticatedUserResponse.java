package com.parkassist.auth.dto;

import com.parkassist.auth.entity.UserRole;

import java.util.UUID;

/**
 * Identity returned at login, refresh and /auth/me. {@code facilityId} is the facility the session works in;
 * it is null for platform administrators.
 */
public record AuthenticatedUserResponse(UUID id, UserRole role, UUID facilityId, String username, String name, String facilityName) {
    public AuthenticatedUserResponse(UUID id, UserRole role, UUID facilityId) {
        this(id, role, facilityId, null, null, null);
    }
}
