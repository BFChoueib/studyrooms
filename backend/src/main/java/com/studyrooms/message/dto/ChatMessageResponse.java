package com.studyrooms.message.dto;

import com.studyrooms.user.dto.UserSummary;

import java.time.Instant;

/**
 * Message broadcast to /topic/rooms/{roomId}.
 * id is null in Phase 4 (not persisted yet) and filled in Phase 5.
 */
public record ChatMessageResponse(
        Long id,
        Long roomId,
        UserSummary sender,
        String content,
        Instant createdAt
) {
}
