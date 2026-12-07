package com.studyrooms.user.dto;

import com.studyrooms.user.entity.User;

import java.time.Instant;

/**
 * Public representation of a user. Never return the entity itself:
 * it contains passwordHash and JPA relations.
 */
public record UserResponse(
        Long id,
        String username,
        String email,
        Instant createdAt
) {
    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getUsername(), user.getEmail(), user.getCreatedAt());
    }
}
