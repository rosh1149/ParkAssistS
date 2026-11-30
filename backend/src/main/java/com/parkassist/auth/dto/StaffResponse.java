package com.parkassist.auth.dto;

import com.parkassist.auth.entity.UserRole;

import java.time.Instant;
import java.util.UUID;

public record StaffResponse(UUID id, String username, String name, UserRole role, String shiftZone, boolean active, Instant createdAt) {
}
