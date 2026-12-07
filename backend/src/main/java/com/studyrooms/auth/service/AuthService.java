package com.studyrooms.auth.service;

import com.studyrooms.auth.dto.AuthResponse;
import com.studyrooms.auth.dto.LoginRequest;
import com.studyrooms.auth.dto.RegisterRequest;
import com.studyrooms.common.exception.ConflictException;
import com.studyrooms.common.exception.NotFoundException;
import com.studyrooms.common.exception.UnauthorizedException;
import com.studyrooms.security.JwtService;
import com.studyrooms.user.dto.UserResponse;
import com.studyrooms.user.entity.User;
import com.studyrooms.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Registration and login logic. Controllers only translate HTTP to method calls.
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    /** Creates the user, hashes the password and immediately returns a JWT. */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String username = normalize(request.username());
        String email = normalize(request.email());

        if (userRepository.existsByUsername(username)) {
            throw new ConflictException("Username already taken");
        }
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("Email already registered");
        }

        User user = User.builder()
                .username(username)
                .email(email)
                .passwordHash(passwordEncoder.encode(request.password())) // BCrypt, never plain text
                .build();

        try {
            // Flush now so unique-constraint violations surface inside this method.
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Username or email already exists");
        }

        return buildAuthResponse(user);
    }

    /** Verifies credentials through Spring Security and returns a fresh JWT. */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String username = normalize(request.username());

        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(username, request.password()));
        } catch (AuthenticationException ex) {
            // Same message for unknown user and wrong password: do not leak which one was wrong.
            throw new UnauthorizedException("Invalid username or password");
        }

        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new NotFoundException("User not found"));

        return buildAuthResponse(user);
    }

    /** Used by GET /api/auth/me; the username comes from the verified JWT. */
    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(String username) {
        User user = userRepository.findByUsername(normalize(username))
                .orElseThrow(() -> new NotFoundException("User not found"));
        return UserResponse.from(user);
    }

    private AuthResponse buildAuthResponse(User user) {
        String token = jwtService.generateToken(user);
        return new AuthResponse(token, "Bearer", jwtService.getExpirationMs(), UserResponse.from(user));
    }

    private String normalize(String value) {
        return value == null ? null : value.trim().toLowerCase(Locale.ROOT);
    }
}
