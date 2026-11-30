package com.parkassist.auth.dto;

import com.parkassist.auth.entity.UserRole;

import java.util.UUID;

public record AuthenticatedUserResponse(UUID id, UserRole role, UUID facilityId) {
}
