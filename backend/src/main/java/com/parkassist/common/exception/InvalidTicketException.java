package com.parkassist.common.exception;

import org.springframework.http.HttpStatus;

public class InvalidTicketException extends ParkAssistException {
    public InvalidTicketException(String message) {
        super(HttpStatus.NOT_FOUND, "INVALID_TICKET", message);
    }
}
