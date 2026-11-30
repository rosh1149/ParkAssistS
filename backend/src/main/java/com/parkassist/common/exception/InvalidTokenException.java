package com.parkassist.common.exception;

import org.springframework.http.HttpStatus;

public class InvalidTokenException extends ParkAssistException {
    public InvalidTokenException(String message) {
        super(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", message);
    }
}
