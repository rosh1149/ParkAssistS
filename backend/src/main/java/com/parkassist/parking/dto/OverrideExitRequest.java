package com.parkassist.parking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Administrator authorisation to release a vehicle with an unpaid balance. */
public record OverrideExitRequest(@NotBlank @Size(min = 10, max = 500) String reason) {
}
