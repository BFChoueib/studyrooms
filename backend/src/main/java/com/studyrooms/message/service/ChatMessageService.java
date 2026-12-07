package com.studyrooms.message.service;

import com.studyrooms.common.exception.NotFoundException;
import com.studyrooms.message.dto.ChatMessageResponse;
import com.studyrooms.message.dto.MessageHistoryResponse;
import com.studyrooms.message.entity.Message;
import com.studyrooms.message.event.MessageCreatedEvent;
import com.studyrooms.message.repository.MessageRepository;
import com.studyrooms.room.repository.RoomMemberRepository;
import com.studyrooms.room.repository.RoomRepository;
import com.studyrooms.security.AuthenticatedUser;
import com.studyrooms.user.dto.UserSummary;
import com.studyrooms.user.entity.User;
import com.studyrooms.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Chat use cases: save + broadcast a new message, and read history.
 * Persistence happens before any subscriber sees the message.
 */
@Service
@RequiredArgsConstructor
public class ChatMessageService {

    private static final int MAX_PAGE_SIZE = 100;

    private final MessageRepository messageRepository;
    private final RoomRepository roomRepository;
    private final RoomMemberRepository roomMemberRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    /** Saves the message, then publishes an event that broadcasts it after commit. */
    @Transactional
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

        Message message = Message.builder()
                .room(roomRepository.getReferenceById(roomId))     // FK only, no extra SELECT
                .sender(userRepository.getReferenceById(sender.id()))
                .content(text)
                .build();

        messageRepository.saveAndFlush(message);   // assigns id + createdAt

        ChatMessageResponse dto = toDto(message);
        eventPublisher.publishEvent(new MessageCreatedEvent(dto));
        return dto;
    }

    /**
     * Returns up to "size" messages older than "beforeId" (or the latest page
     * when beforeId is null), ordered oldest -> newest.
     */
    @Transactional(readOnly = true)
    public MessageHistoryResponse getHistory(Long roomId, Long beforeId, int size, String username) {
        if (!roomRepository.existsById(roomId)) {
            throw new NotFoundException("Room not found: " + roomId);
        }

        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new NotFoundException("User not found: " + username));

        if (!roomMemberRepository.existsByRoom_IdAndUser_Id(roomId, user.getId())) {
            throw new AccessDeniedException("Join the room before reading its messages");
        }

        int pageSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        PageRequest limit = PageRequest.of(0, pageSize + 1);  // +1 row tells us if more exist

        List<Message> found = beforeId == null
                ? messageRepository.findLatest(roomId, limit)
                : messageRepository.findOlderThan(roomId, beforeId, limit);

        boolean hasMore = found.size() > pageSize;
        List<Message> page = hasMore ? found.subList(0, pageSize) : found;

        List<ChatMessageResponse> messages = new ArrayList<>(page.stream()
                .map(this::toDto)
                .toList());

        // Query returned newest-first; the API returns oldest-first for the UI.
        Collections.reverse(messages);

        Long nextCursor = hasMore && !messages.isEmpty() ? messages.get(0).id() : null;
        return new MessageHistoryResponse(List.copyOf(messages), hasMore, nextCursor);
    }

    private ChatMessageResponse toDto(Message message) {
        return new ChatMessageResponse(
                message.getId(),
                message.getRoom().getId(),
                new UserSummary(message.getSender().getId(), message.getSender().getUsername()),
                message.getContent(),
                message.getCreatedAt());
    }
}
