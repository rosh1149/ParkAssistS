package com.parkassist.auth.service;

import org.springframework.security.core.AuthenticationException;

/** Raised while authenticating a request whose token is valid but whose access has since been withdrawn. */
public class AccessRevokedException extends AuthenticationException {
    private final String code;

    public AccessRevokedException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
