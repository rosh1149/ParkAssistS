package com.parkassist.allocation.dto;

import com.parkassist.allocation.entity.AssignmentStatus;

import java.time.Instant;
import java.util.UUID;

public record AssignmentResponse(UUID assignmentId, AssignmentStatus status, Instant expiresAt, UUID areaId, UUID slotId) {
}
