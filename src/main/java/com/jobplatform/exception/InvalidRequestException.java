package com.jobplatform.exception;

/** The request is well-formed JSON but breaks a business rule. Maps to HTTP 400. */
public class InvalidRequestException extends RuntimeException {
    public InvalidRequestException(String message) {
        super(message);
    }
}
