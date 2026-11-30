package com.parkassist.common.exception;

import org.springframework.http.HttpStatus;

public class DuplicateUsernameException extends ParkAssistException {
    public DuplicateUsernameException(String message) {
        super(HttpStatus.CONFLICT, "DUPLICATE_USERNAME", message);
    }
}
