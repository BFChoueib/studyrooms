package com.studyrooms.message.event;

import com.studyrooms.message.dto.ChatMessageResponse;

/**
 * Published after a message is saved. The broadcaster listens for it and only
 * sends it to subscribers once the database transaction has committed.
 */
public record MessageCreatedEvent(ChatMessageResponse message) {
}
