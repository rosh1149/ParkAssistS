package com.parkassist.common.api;

import java.time.Instant;

public record ErrorResponse(Instant timestamp, int status, String code, String message, Object details) {
    public ErrorResponse(Instant timestamp, int status, String code, String message) {
        this(timestamp, status, code, message, null);
    }
}
