package com.studyrooms.message.controller;

import com.studyrooms.message.dto.TypingRequest;
import com.studyrooms.message.service.TypingService;
import com.studyrooms.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Controller;

import java.security.Principal;

/** STOMP endpoint: /app/rooms/{roomId}/typing */
@Controller
@RequiredArgsConstructor
public class TypingController {

    private final TypingService typingService;

    @MessageMapping("/rooms/{roomId}/typing")
    public void typing(@DestinationVariable Long roomId,
                       @Payload TypingRequest request,
                       Principal principal) {
        if (!(principal instanceof AuthenticatedUser user)) {
            throw new IllegalStateException("Not authenticated");
        }
        // Membership was already checked by StompAuthChannelInterceptor.
        typingService.publish(roomId, user, request.typing());
    }
}
