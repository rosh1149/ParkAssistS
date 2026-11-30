package com.parkassist.common.exception;

import org.springframework.http.HttpStatus;

public class UnauthorizedOperationException extends ParkAssistException {
    public UnauthorizedOperationException(String message) {
        super(HttpStatus.FORBIDDEN, "FORBIDDEN_OPERATION", message);
    }
}
