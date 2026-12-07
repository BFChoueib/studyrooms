package com.studyrooms.auth.dto;

import com.studyrooms.user.dto.UserResponse;

/**
 * Returned after a successful register or login.
 * The frontend stores "token" and sends it as "Authorization: Bearer <token>".
 */
public record AuthResponse(
        String token,
        String tokenType,
        long expiresInMs,
        UserResponse user
) {
}
