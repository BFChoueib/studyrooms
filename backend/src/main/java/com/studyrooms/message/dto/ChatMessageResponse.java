package com.studyrooms.message.dto;

import com.studyrooms.message.entity.MessageType;
import com.studyrooms.user.dto.UserSummary;

import java.time.Instant;

/**
 * Message payload used both for live WebSocket broadcasts and REST history.
 * type is TEXT or FILE; file is null for text messages.
 */
public record ChatMessageResponse(
        Long id,
        Long roomId,
        UserSummary sender,
        String content,
        Instant createdAt,
        MessageType type,
        FileAttachment file
) {
}
