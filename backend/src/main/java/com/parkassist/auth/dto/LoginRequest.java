package com.parkassist.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank @Size(min = 1, max = 100, message = "Username must be between 1 and 100 characters")
        String username,

        @NotBlank @Size(min = 1, max = 100, message = "Password must be between 1 and 100 characters")
        String password,

        String captchaId,

        String captchaAnswer
) {
    /** JSON binding always uses this canonical constructor. */
    @com.fasterxml.jackson.annotation.JsonCreator
    public LoginRequest {
    }

    public LoginRequest(String username, String password) {
        this(username, password, null, null);
    }
}
