package com.parkassist.common.exception;

import org.springframework.http.HttpStatus;

public class ConflictException extends ParkAssistException {
    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, "CONFLICT", message);
    }
}
