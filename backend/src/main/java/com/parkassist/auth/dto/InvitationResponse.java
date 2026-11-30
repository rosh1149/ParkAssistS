package com.parkassist.auth.dto;

import com.parkassist.auth.entity.UserRole;

import java.time.Instant;
import java.util.UUID;

/** Invitation as shown to Super Admins. Status: ACTIVE, EXPIRED, REVOKED or EXHAUSTED. */
public record InvitationResponse(
        UUID id,
        String code,
        UUID facilityId,
        UserRole role,
        Instant expiresAt,
        String createdBy,
        Instant createdAt,
        int maxUses,
        int useCount,
        boolean requiresApproval,
        String intendedFor,
        String status,
        Instant lastUsedAt,
        String lastUsedBy,
        Instant revokedAt,
        String revokedBy
) {
}
