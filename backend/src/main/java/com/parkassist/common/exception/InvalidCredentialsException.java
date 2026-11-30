package com.parkassist.common.exception;

import org.springframework.http.HttpStatus;

public class InvalidCredentialsException extends ParkAssistException {
    public InvalidCredentialsException() {
        super(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Username or password is invalid.");
    }
}
