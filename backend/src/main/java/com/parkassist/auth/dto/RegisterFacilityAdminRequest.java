package com.parkassist.auth.dto;

import com.parkassist.facility.entity.FacilityType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Public facility registration: the initial platform setup, or a registration made with an invitation code.
 * The location and contact fields are optional for backwards compatibility with earlier clients.
 */
public record RegisterFacilityAdminRequest(
        @NotBlank @Size(max = 150) String facilityName,
        @NotNull FacilityType facilityType,
        @NotBlank(message = "Facility address is required")
        @Size(min = 3, max = 255, message = "Facility address must be between 3 and 255 characters")
        String address,
        @NotNull(message = "Hold timeout seconds is required")
        @Min(value = 30, message = "Hold timeout must be at least 30 seconds")
        @Max(value = 600, message = "Hold timeout must be at most 600 seconds")
        Integer holdTimeoutSeconds,
        @NotBlank @Size(max = 150) String adminName,
        @NotBlank @Size(min = 3, max = 100)
        @Pattern(regexp = "[A-Za-z0-9._-]+", message = "Username must contain only letters, numbers, dots, hyphens, and underscores")
        String username,
        @NotBlank @Size(min = 8, max = 100)
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).*$", message = "Password must contain at least one letter and one number")
        String password,
        String confirmPassword,
        @Size(max = 40) String invitationCode,
        @Size(max = 100) String city,
        @Size(max = 100) String state,
        @Pattern(regexp = "^$|^[A-Za-z0-9 -]{3,12}$", message = "Postal code must be 3-12 letters or digits") String postalCode,
        @Pattern(regexp = "^$|^[+0-9 ()-]{7,20}$", message = "Contact number must be 7-20 digits") String contactPhone,
        @Email(message = "Enter a valid email address") @Size(max = 150) String contactEmail,
        @Min(value = 1, message = "Total capacity must be at least 1") @Max(value = 100000) Integer totalCapacity,
        @Min(value = 1, message = "Number of floors must be at least 1") @Max(value = 200) Integer floors,
        @Size(max = 100) String operatingHours,
        @Size(max = 1000) String description
) {
    /** JSON binding always uses this canonical constructor. */
    @com.fasterxml.jackson.annotation.JsonCreator
    public RegisterFacilityAdminRequest {
        if (holdTimeoutSeconds == null) {
            holdTimeoutSeconds = 120;
        }
        if (confirmPassword != null && !confirmPassword.isBlank() && password != null && !password.equals(confirmPassword)) {
            throw new IllegalArgumentException("Password and confirm password do not match");
        }
    }

    public RegisterFacilityAdminRequest(String facilityName, FacilityType facilityType, String address, Integer holdTimeoutSeconds,
                                        String adminName, String username, String password, String confirmPassword, String invitationCode) {
        this(facilityName, facilityType, address, holdTimeoutSeconds, adminName, username, password, confirmPassword, invitationCode,
                null, null, null, null, null, null, null, null, null);
    }

    // Backwards-compatible constructor for existing tests
    public RegisterFacilityAdminRequest(String facilityName, FacilityType facilityType, String address, Integer holdTimeoutSeconds,
                                        String adminName, String username, String password) {
        this(facilityName, facilityType, address != null ? address : "Default Facility Address, City",
                holdTimeoutSeconds != null ? holdTimeoutSeconds : 120, adminName, username, password, null, null);
    }

    public com.parkassist.facility.dto.FacilityDetails facilityDetails() {
        return new com.parkassist.facility.dto.FacilityDetails(facilityName, facilityType, address, holdTimeoutSeconds, city, state,
                postalCode, contactPhone, contactEmail, totalCapacity, floors, operatingHours, description);
    }
}
