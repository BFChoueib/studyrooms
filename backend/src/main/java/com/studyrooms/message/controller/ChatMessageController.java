package com.studyrooms.message.controller;

import com.studyrooms.message.dto.SendMessageRequest;
import com.studyrooms.message.service.ChatMessageService;
import com.studyrooms.security.AuthenticatedUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Controller;

import java.security.Principal;

/**
 * STOMP endpoint: clients SEND to /app/rooms/{roomId}/send.
 * The reply is not returned here; it is broadcast to /topic/rooms/{roomId}.
 */
@Controller
@RequiredArgsConstructor
public class ChatMessageController {

    private final ChatMessageService chatMessageService;

    @MessageMapping("/rooms/{roomId}/send")
    public void send(@DestinationVariable Long roomId,
                     @Valid @Payload SendMessageRequest request,
                     Principal principal) {
        if (!(principal instanceof AuthenticatedUser user)) {
            throw new IllegalStateException("Not authenticated");
        }
        chatMessageService.sendMessage(roomId, user, request.content());
    }
}
