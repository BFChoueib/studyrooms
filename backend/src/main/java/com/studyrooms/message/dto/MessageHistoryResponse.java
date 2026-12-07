package com.studyrooms.message.dto;

import java.util.List;

/**
 * One page of room history, ordered oldest -> newest so the UI can render
 * directly with the newest message at the bottom.
 *
 * nextCursor is the id to pass as ?before=... to load older messages,
 * or null when the beginning of the conversation has been reached.
 */
public record MessageHistoryResponse(
        List<ChatMessageResponse> messages,
        boolean hasMore,
        Long nextCursor
) {
}
