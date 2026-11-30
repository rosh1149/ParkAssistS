package com.parkassist.common.exception;

import com.parkassist.auth.dto.CaptchaChallenge;
import org.springframework.http.HttpStatus;

public class CaptchaRequiredException extends ParkAssistException {

    private final CaptchaChallenge challenge;

    public CaptchaRequiredException(String message, CaptchaChallenge challenge) {
        super(HttpStatus.BAD_REQUEST, "CAPTCHA_REQUIRED", message);
        this.challenge = challenge;
    }

    public CaptchaChallenge getChallenge() {
        return challenge;
    }
}
