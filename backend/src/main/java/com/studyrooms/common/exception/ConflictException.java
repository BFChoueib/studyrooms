package com.studyrooms.common.exception;

/** The resource already exists or conflicts with current state (409). */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
