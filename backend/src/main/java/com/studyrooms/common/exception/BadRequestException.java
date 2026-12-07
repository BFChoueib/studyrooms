package com.studyrooms.common.exception;

/** Request is valid JSON but breaks a business rule (400). */
public class BadRequestException extends RuntimeException {
    public BadRequestException(String message) {
        super(message);
    }
}
