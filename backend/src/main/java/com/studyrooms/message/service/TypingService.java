package com.studyrooms.message.service;

import com.studyrooms.message.dto.TypingEvent;
import com.studyrooms.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

/**
 * Typing indicators are ephemeral: nothing is persisted. The STOMP interceptor
 * enforces that only room members can reach this service.
 */
@Service
@RequiredArgsConstructor
public class TypingService {

    private final SimpMessagingTemplate messagingTemplate;

    public void publish(Long roomId, AuthenticatedUser user, boolean typing) {
        messagingTemplate.convertAndSend(
                "/topic/rooms/" + roomId + "/typing",
                new TypingEvent(roomId, user.id(), user.username(), typing));
    }
}
