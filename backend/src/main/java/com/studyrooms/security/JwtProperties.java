package com.studyrooms.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds the "app.jwt.*" section of application.yml.
 * Values come from environment variables (JWT_SECRET, JWT_EXPIRATION_MS).
 *
 * @param secret       HMAC signing key, at least 32 bytes (longer keys upgrade HS256 -> HS384/HS512)
 * @param expirationMs token lifetime in milliseconds
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(String secret, long expirationMs) {
}
