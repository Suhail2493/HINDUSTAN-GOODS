package com.store.exception;

import org.springframework.http.HttpStatus;

public class PaymentException extends ApiException {
    public PaymentException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }

    public PaymentException(String message, Throwable cause) {
        super(HttpStatus.BAD_GATEWAY, message, cause);
    }
}
