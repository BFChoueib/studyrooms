package com.studyrooms.auth.service;

import com.studyrooms.auth.dto.AuthResponse;
import com.studyrooms.auth.dto.LoginRequest;
import com.studyrooms.auth.dto.RegisterRequest;
import com.studyrooms.common.exception.ConflictException;
import com.studyrooms.common.exception.UnauthorizedException;
import com.studyrooms.security.JwtService;
import com.studyrooms.user.entity.User;
import com.studyrooms.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private JwtService jwtService;

    @InjectMocks
    private AuthService authService;

    @Test
    void registerNormalizesInputHashesPasswordAndReturnsToken() {
        when(userRepository.existsByUsername("sara")).thenReturn(false);
        when(userRepository.existsByEmail("sara@example.com")).thenReturn(false);
        when(passwordEncoder.encode("Password123!")).thenReturn("$2a$10$hashed");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(jwtService.generateToken(any(User.class))).thenReturn("jwt-token");
        when(jwtService.getExpirationMs()).thenReturn(86_400_000L);

        AuthResponse response = authService.register(
                new RegisterRequest("  Sara ", "SARA@Example.com", "Password123!"));

        assertEquals("jwt-token", response.token());
        assertEquals("Bearer", response.tokenType());
        assertEquals("sara", response.user().username());
        assertEquals("sara@example.com", response.user().email());

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(saved.capture());
        assertEquals("$2a$10$hashed", saved.getValue().getPasswordHash());
        assertEquals("sara", saved.getValue().getUsername());
    }

    @Test
    void registerRejectsDuplicateUsername() {
        when(userRepository.existsByUsername("sara")).thenReturn(true);

        assertThrows(ConflictException.class, () -> authService.register(
                new RegisterRequest("sara", "sara@example.com", "Password123!")));

        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void loginReturnsTokenForValidCredentials() {
        User user = User.builder()
                .id(1L)
                .username("sara")
                .email("sara@example.com")
                .passwordHash("$2a$10$hashed")
                .build();

        when(userRepository.findByUsername("sara")).thenReturn(Optional.of(user));
        when(jwtService.generateToken(user)).thenReturn("jwt-token");
        when(jwtService.getExpirationMs()).thenReturn(86_400_000L);

        AuthResponse response = authService.login(new LoginRequest("SARA", "Password123!"));

        assertEquals("jwt-token", response.token());
        assertEquals("sara", response.user().username());
        verify(authenticationManager).authenticate(any());
    }

    @Test
    void loginHidesWhetherUsernameOrPasswordWasWrong() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("bad"));

        UnauthorizedException exception = assertThrows(UnauthorizedException.class,
                () -> authService.login(new LoginRequest("sara", "wrong")));

        assertEquals("Invalid username or password", exception.getMessage());
    }
}
