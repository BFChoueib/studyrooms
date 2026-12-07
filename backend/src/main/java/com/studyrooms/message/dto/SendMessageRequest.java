package com.studyrooms.message.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Payload sent by the client to /app/rooms/{roomId}/send. */
public record SendMessageRequest(

        @NotBlank(message = "Message cannot be empty")
        @Size(max = 4000, message = "Message must be at most 4000 characters")
        String content
) {
}
