package com.parkassist.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record AdminRecoveryRequest(
        @NotNull UUID facilityId,
        @NotBlank @Size(max = 150) String name,
        @NotBlank @Size(min = 3, max = 100)
        @Pattern(regexp = "[A-Za-z0-9._-]+", message = "Username must contain only letters, numbers, dots, hyphens, and underscores")
        String username,
        @NotBlank @Size(min = 8, max = 100)
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).*$", message = "Password must contain at least one letter and one number")
        String password
) {
}
