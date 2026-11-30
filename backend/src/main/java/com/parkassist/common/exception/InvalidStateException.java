package com.parkassist.common.exception;

import org.springframework.http.HttpStatus;

public class InvalidStateException extends ParkAssistException {
    public InvalidStateException(String message) {
        super(HttpStatus.CONFLICT, "INVALID_STATE", message);
    }
}
