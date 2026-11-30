package com.parkassist.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MfaVerifyRequest(
        @NotBlank String mfaToken,
        @NotBlank @Size(min = 6, max = 8) String code
) {
}
