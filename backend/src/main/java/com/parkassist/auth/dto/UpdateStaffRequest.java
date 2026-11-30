package com.parkassist.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateStaffRequest(@NotBlank @Size(max = 150) String name, @Size(max = 100) String shiftZone, boolean active) {
}
