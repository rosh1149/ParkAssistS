package com.parkassist.auth.dto;

import com.parkassist.auth.entity.UserRole;
import java.time.Instant;
import java.util.UUID;

public record InvitationResponse(
        UUID id,
        String code,
        UUID facilityId,
        UserRole role,
        Instant expiresAt,
        String createdBy
) {
}
