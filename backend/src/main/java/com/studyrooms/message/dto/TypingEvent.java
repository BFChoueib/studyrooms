package com.studyrooms.message.dto;

/** Broadcast to /topic/rooms/{id}/typing. */
public record TypingEvent(
        Long roomId,
        Long userId,
        String username,
        boolean typing
) {
}
