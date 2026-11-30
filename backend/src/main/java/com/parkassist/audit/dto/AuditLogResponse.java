package com.parkassist.audit.dto;

import com.parkassist.audit.entity.AuditActionType;

import java.time.Instant;
import java.util.UUID;

public record AuditLogResponse(UUID id, UUID actorUserId, String actorName, AuditActionType action, Instant timestamp, String notes, UUID originalSlotId, UUID selectedSlotId) {
}
