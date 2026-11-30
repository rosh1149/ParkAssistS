package com.parkassist.auth.dto;

import com.parkassist.auth.entity.UserRole;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record CreateInvitationRequest(
        UUID facilityId,
        @NotNull UserRole role,
        Integer expiresInHours
) {
}
