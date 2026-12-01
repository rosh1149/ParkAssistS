package com.parkassist.auth.dto;

import com.parkassist.auth.entity.UserRole;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Invitation to register a facility. Created only by Super Admins.
 *
 * @param requiresApproval when true (the default), registrations made with the code wait for approval
 */
public record CreateInvitationRequest(
        UUID facilityId,
        UserRole role,
        @Min(1) @Max(720) Integer expiresInHours,
        @Min(1) @Max(1000) Integer maxUses,
        Boolean requiresApproval,
        @Size(max = 150) String intendedFor
) {
    /** JSON binding always uses this canonical constructor. */
    @com.fasterxml.jackson.annotation.JsonCreator
    public CreateInvitationRequest {
    }

    /** Internal single-use, pre-approved invitation (used by provisioning tooling and tests). */
    public CreateInvitationRequest(UUID facilityId, UserRole role, Integer expiresInHours) {
        this(facilityId, role, expiresInHours, 1, false, null);
    }
}
