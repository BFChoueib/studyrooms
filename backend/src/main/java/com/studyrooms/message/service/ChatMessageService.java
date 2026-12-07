package com.studyrooms.message.service;

import com.studyrooms.message.dto.ChatMessageResponse;
import com.studyrooms.room.repository.RoomMemberRepository;
import com.studyrooms.security.AuthenticatedUser;
import com.studyrooms.user.dto.UserSummary;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Live chat for Phase 4: validates membership, builds the DTO and broadcasts.
 * Phase 5 adds "save to PostgreSQL before broadcasting" here.
 */
@Service
@RequiredArgsConstructor
public class ChatMessageService {

    public static final String ROOM_TOPIC_PREFIX = "/topic/rooms/";

    private final RoomMemberRepository roomMemberRepository;
    private final SimpMessagingTemplate messagingTemplate;

    public ChatMessageResponse sendMessage(Long roomId, AuthenticatedUser sender, String content) {
        // Defense in depth: the STOMP interceptor already checked membership.
        if (!roomMemberRepository.existsByRoom_IdAndUser_Id(roomId, sender.id())) {
            throw new AccessDeniedException("You must join this room before you can send messages");
        }

        String text = content == null ? "" : content.trim();
        if (text.isEmpty()) {
            throw new IllegalArgumentException("Message cannot be empty");
        }
        if (text.length() > 4000) {
            throw new IllegalArgumentException("Message must be at most 4000 characters");
        }

        ChatMessageResponse message = new ChatMessageResponse(
                null,                                   // no DB id yet
                roomId,
                new UserSummary(sender.id(), sender.username()),
                text,
                Instant.now());

        // Broadcast to every subscriber of this room topic.
        messagingTemplate.convertAndSend(ROOM_TOPIC_PREFIX + roomId, message);
        return message;
    }
}
