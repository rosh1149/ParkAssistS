package com.parkassist.common.exception;

import org.springframework.http.HttpStatus;

public class ForbiddenException extends ParkAssistException {
    public ForbiddenException(String message) {
        super(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }
}
