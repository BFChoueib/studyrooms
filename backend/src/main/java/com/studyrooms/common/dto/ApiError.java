package com.studyrooms.common.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.Map;

/**
 * Single JSON shape for every error returned by the API.
 * Example:
 * {
 *   "timestamp": "2026-12-07T08:30:00Z",
 *   "status": 409,
 *   "error": "Conflict",
 *   "message": "Username already taken",
 *   "path": "/api/auth/register"
 * }
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> fieldErrors
) {

    /** Error without field-level details. */
    public static ApiError of(HttpStatus status, String message, String path) {
        return new ApiError(Instant.now(), status.value(), status.getReasonPhrase(), message, path, null);
    }

    /** Validation error with per-field messages. */
    public static ApiError validation(String message, String path, Map<String, String> fieldErrors) {
        return new ApiError(Instant.now(), HttpStatus.BAD_REQUEST.value(),
                HttpStatus.BAD_REQUEST.getReasonPhrase(), message, path, fieldErrors);
    }
}
