package com.studyrooms.security;

import com.studyrooms.user.entity.User;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private static final String SECRET =
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    private final JwtService jwtService = new JwtService(new JwtProperties(SECRET, 60_000));

    private final User user = User.builder()
            .id(7L)
            .username("sara")
            .email("sara@example.com")
            .passwordHash("$2a$10$hash")
            .build();

    @Test
    void generatedTokenCanBeVerifiedAndContainsTheUsername() {
        String token = jwtService.generateToken(user);

        assertEquals("sara", jwtService.extractUsername(token));
        assertTrue(token.split("\\.").length == 3, "a JWT has header.payload.signature");
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = jwtService.generateToken(user);

        assertThrows(JwtException.class, () -> jwtService.extractUsername(token + "tampered"));
    }

    @Test
    void shortSecretFailsFastAtStartup() {
        assertThrows(IllegalStateException.class,
                () -> new JwtService(new JwtProperties("too-short", 60_000)));
    }
}
