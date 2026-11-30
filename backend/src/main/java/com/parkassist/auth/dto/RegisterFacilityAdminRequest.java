package com.parkassist.auth.dto;

import com.parkassist.facility.entity.FacilityType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterFacilityAdminRequest(

        @NotBlank
        @Size(max = 150)
        String facilityName,

        @NotNull
        FacilityType facilityType,

        @NotBlank(message = "Facility address is required")
        @Size(min = 3, max = 255, message = "Facility address must be between 3 and 255 characters")
        String address,

        @NotNull(message = "Hold timeout seconds is required")
        @Min(value = 30, message = "Hold timeout must be at least 30 seconds")
        @Max(value = 600, message = "Hold timeout must be at most 600 seconds")
        Integer holdTimeoutSeconds,

        @NotBlank
        @Size(max = 150)
        String adminName,

        @NotBlank
        @Size(min = 3, max = 100)
        @Pattern(regexp = "[A-Za-z0-9._-]+", message = "Username must contain only letters, numbers, dots, hyphens, and underscores")
        String username,

        @NotBlank
        @Size(min = 8, max = 100)
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).*$", message = "Password must contain at least one letter and one number")
        String password,

        String confirmPassword,

        String invitationCode
) {
    public RegisterFacilityAdminRequest {
        if (holdTimeoutSeconds == null) {
            holdTimeoutSeconds = 120;
        }
        if (confirmPassword != null && !confirmPassword.isBlank() && !password.equals(confirmPassword)) {
            throw new IllegalArgumentException("Password and confirm password do not match");
        }
    }

    // Backwards-compatible constructor for existing tests
    public RegisterFacilityAdminRequest(
            String facilityName,
            FacilityType facilityType,
            String address,
            Integer holdTimeoutSeconds,
            String adminName,
            String username,
            String password
    ) {
        this(
                facilityName,
                facilityType,
                address != null ? address : "Default Facility Address, City",
                holdTimeoutSeconds != null ? holdTimeoutSeconds : 120,
                adminName,
                username,
                password,
                null,
                null
        );
    }
}
