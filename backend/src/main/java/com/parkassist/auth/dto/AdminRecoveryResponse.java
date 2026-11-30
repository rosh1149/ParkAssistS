package com.parkassist.auth.dto;

import java.util.UUID;

public record AdminRecoveryResponse(UUID userId, UUID facilityId, String username, String message) {
}
