package com.parkassist.common.exception;

import org.springframework.http.HttpStatus;

public class ConflictException extends ParkAssistException {
    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, "CONFLICT", message);
    }

    public ConflictException(String code, String message) {
        super(HttpStatus.CONFLICT, code, message);
    }
}
