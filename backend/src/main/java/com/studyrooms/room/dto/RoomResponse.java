package com.studyrooms.room.dto;

import com.studyrooms.user.dto.UserSummary;

import java.time.Instant;

/**
 * Room data returned by the API.
 * memberCount and joined are computed for the calling user.
 */
public record RoomResponse(
        Long id,
        String name,
        String description,
        UserSummary createdBy,
        Instant createdAt,
        long memberCount,
        boolean joined
) {
}
