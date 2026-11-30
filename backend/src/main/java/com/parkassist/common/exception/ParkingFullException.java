package com.parkassist.common.exception;

import org.springframework.http.HttpStatus;

public class ParkingFullException extends ParkAssistException {
    public ParkingFullException(String message) {
        super(HttpStatus.CONFLICT, "PARKING_FULL", message);
    }
}
