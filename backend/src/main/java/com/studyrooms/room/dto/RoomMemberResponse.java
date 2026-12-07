package com.studyrooms.room.dto;

import java.time.Instant;

/** One entry of GET /api/rooms/{id}/members. */
public record RoomMemberResponse(
        Long userId,
        String username,
        Instant joinedAt
) {
}
