package com.parkassist.common.exception;

import org.springframework.http.HttpStatus;

public class NoSuitableSlotException extends ParkAssistException {
    public NoSuitableSlotException(String message) {
        super(HttpStatus.CONFLICT, "NO_SUITABLE_SLOT", message);
    }
}
