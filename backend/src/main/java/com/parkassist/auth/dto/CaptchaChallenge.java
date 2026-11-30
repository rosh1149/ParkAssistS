package com.parkassist.auth.dto;

public record CaptchaChallenge(
        String challengeId,
        String question
) {
}
