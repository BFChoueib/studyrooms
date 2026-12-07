package com.studyrooms.security;

import com.studyrooms.user.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

/**
 * Creates and verifies JWTs (JSON Web Tokens).
 *
 * A JWT has three Base64Url parts: header.payload.signature.
 * The payload is readable by anyone, but the signature proves the token was
 * issued by our server. Never put secrets inside a JWT.
 */
@Service
public class JwtService {

    /** Minimum key length for HS256 is 256 bits (32 bytes). */
    private static final int MIN_SECRET_BYTES = 32;

    private final SecretKey signingKey;
    private final long expirationMs;

    public JwtService(JwtProperties properties) {
        if (properties.secret() == null || properties.secret().getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "JWT_SECRET must be at least " + MIN_SECRET_BYTES + " bytes long. Check your .env file.");
        }
        this.signingKey = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
        this.expirationMs = properties.expirationMs();
    }

    /** Builds a signed token for the given user. */
    public String generateToken(User user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(user.getUsername())          // who the token belongs to
                .claim("uid", user.getId())           // handy extra claims
                .claim("email", user.getEmail())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusMillis(expirationMs)))
                .signWith(signingKey)                 // jjwt picks HS256/384/512 from the key length
                .compact();
    }

    /**
     * Reads the subject (username) after verifying the signature and expiry.
     *
     * @throws JwtException if the token is invalid, tampered with or expired
     */
    public String extractUsername(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return claims.getSubject();
    }

    public long getExpirationMs() {
        return expirationMs;
    }
}
