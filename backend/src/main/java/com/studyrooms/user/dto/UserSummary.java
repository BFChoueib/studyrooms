package com.studyrooms.user.dto;

import com.studyrooms.user.entity.User;

/** Minimal, safe representation of a user inside other DTOs. */
public record UserSummary(
        Long id,
        String username
) {
    public static UserSummary from(User user) {
        return new UserSummary(user.getId(), user.getUsername());
    }
}
