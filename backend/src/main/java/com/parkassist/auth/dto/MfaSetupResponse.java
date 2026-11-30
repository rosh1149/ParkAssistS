package com.parkassist.auth.dto;

public record MfaSetupResponse(
        String secret,
        String qrCodeUri,
        String instructions
) {
}
