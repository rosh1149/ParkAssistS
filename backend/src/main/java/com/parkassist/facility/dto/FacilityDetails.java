package com.parkassist.facility.dto;

import com.parkassist.facility.entity.FacilityType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Descriptive facility information shared by registration, approval and editing. */
public record FacilityDetails(
        @NotBlank(message = "Facility name is required") @Size(max = 150) String name,
        @NotNull(message = "Facility type is required") FacilityType facilityType,
        @NotBlank(message = "Address is required") @Size(min = 3, max = 255) String address,
        @Min(30) @Max(600) Integer holdTimeoutSeconds,
        @Size(max = 100) String city,
        @Size(max = 100) String state,
        @Pattern(regexp = "^$|^[A-Za-z0-9 -]{3,12}$", message = "Postal code must be 3-12 letters or digits") String postalCode,
        @Pattern(regexp = "^$|^[+0-9 ()-]{7,20}$", message = "Contact number must be 7-20 digits") String contactPhone,
        @Email(message = "Enter a valid email address") @Size(max = 150) String contactEmail,
        @Min(1) @Max(100000) Integer totalCapacity,
        @Min(1) @Max(200) Integer floors,
        @Size(max = 100) String operatingHours,
        @Size(max = 1000) String description
) {
    public String cityKey() {
        return city == null ? "" : city.trim();
    }
}
