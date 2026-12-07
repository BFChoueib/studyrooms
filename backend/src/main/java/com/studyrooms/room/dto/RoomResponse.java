package com.studyrooms.room.dto;

import com.studyrooms.room.entity.RoomType;
import com.studyrooms.user.dto.UserSummary;

import java.time.Instant;

/**
 * Room data returned by the API.
 * memberCount, joined and unreadCount are computed for the calling user.
 */
public record RoomResponse(
        Long id,
        String name,
        String description,
        UserSummary createdBy,
        Instant createdAt,
        RoomType type,
        long memberCount,
        boolean joined,
        long unreadCount
) {
}
