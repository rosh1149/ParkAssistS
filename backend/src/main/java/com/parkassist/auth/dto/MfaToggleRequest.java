package com.parkassist.auth.dto;

import jakarta.validation.constraints.NotNull;

public record MfaToggleRequest(
        @NotNull Boolean enable,
        String code
) {
}
