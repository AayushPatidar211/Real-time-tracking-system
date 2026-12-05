package com.transport.exception;

import org.springframework.http.HttpStatus;

public class ConflictException extends ApiException {
    public ConflictException(String message, String code) {
        super(HttpStatus.CONFLICT, code, message);
    }
}
