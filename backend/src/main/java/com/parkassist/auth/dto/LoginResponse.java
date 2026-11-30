package com.parkassist.auth.dto;

public record LoginResponse(
        String token,
        String refreshToken,
        AuthenticatedUserResponse user,
        boolean mfaRequired,
        String mfaToken,
        boolean captchaRequired,
        CaptchaChallenge captchaChallenge
) {
    public LoginResponse(String token, AuthenticatedUserResponse user) {
        this(token, null, user, false, null, false, null);
    }

    public LoginResponse(String token, String refreshToken, AuthenticatedUserResponse user) {
        this(token, refreshToken, user, false, null, false, null);
    }

    public static LoginResponse mfaRequired(String mfaToken) {
        return new LoginResponse(null, null, null, true, mfaToken, false, null);
    }

    public static LoginResponse captchaRequired(CaptchaChallenge challenge) {
        return new LoginResponse(null, null, null, false, null, true, challenge);
    }
}
