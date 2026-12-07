package com.studyrooms.message.service;

import com.studyrooms.common.exception.BadRequestException;
import com.studyrooms.common.exception.NotFoundException;
import com.studyrooms.file.FileStorageService;
import com.studyrooms.file.StoredFile;
import com.studyrooms.message.dto.ChatMessageResponse;
import com.studyrooms.message.dto.FileAttachment;
import com.studyrooms.message.dto.MessageHistoryResponse;
import com.studyrooms.message.entity.Message;
import com.studyrooms.message.entity.MessageType;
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
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Chat use cases: save + broadcast text/file messages, and read history.
 * Persistence happens before any subscriber sees a message.
 */
@Service
@RequiredArgsConstructor
public class ChatMessageService {

    private static final int MAX_PAGE_SIZE = 100;

    private final MessageRepository messageRepository;
    private final RoomRepository roomRepository;
    private final RoomMemberRepository roomMemberRepository;
    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;
    private final ApplicationEventPublisher eventPublisher;

    /** Saves a text message, then publishes an event that broadcasts it after commit. */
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
                .type(MessageType.TEXT)
                .build();

        // saveAndFlush returns the managed entity with id + createdAt populated.
        message = messageRepository.saveAndFlush(message);

        ChatMessageResponse dto = toDto(message);
        eventPublisher.publishEvent(new MessageCreatedEvent(dto));
        return dto;
    }

    /**
     * Stores the file on disk and saves a FILE message. If the transaction rolls
     * back, the orphaned file is deleted again.
     */
    @Transactional
    public ChatMessageResponse sendFileMessage(Long roomId, String username, MultipartFile file, String caption) {
        User sender = userRepository.findByUsername(username)
                .orElseThrow(() -> new NotFoundException("User not found: " + username));

        if (!roomMemberRepository.existsByRoom_IdAndUser_Id(roomId, sender.getId())) {
            throw new AccessDeniedException("You must join this room before you can share files");
        }

        String text = caption == null ? "" : caption.trim();
        if (text.length() > 4000) {
            throw new BadRequestException("Caption must be at most 4000 characters");
        }

        StoredFile stored = fileStorageService.store(file);

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != TransactionSynchronization.STATUS_COMMITTED) {
                    fileStorageService.delete(stored.storedName());
                }
            }
        });

        Message message = Message.builder()
                .room(roomRepository.getReferenceById(roomId))
                .sender(sender)
                .content(text)
                .type(MessageType.FILE)
                .fileName(stored.originalName())
                .fileStoredName(stored.storedName())
                .fileSize(stored.size())
                .fileContentType(stored.contentType())
                .build();

        message = messageRepository.saveAndFlush(message);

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
        FileAttachment attachment = null;
        if (message.getType() == MessageType.FILE && message.getFileStoredName() != null) {
            attachment = new FileAttachment(
                    message.getFileName(),
                    message.getFileSize() == null ? 0 : message.getFileSize(),
                    message.getFileContentType(),
                    "/api/rooms/" + message.getRoom().getId() + "/files/" + message.getId());
        }

        return new ChatMessageResponse(
                message.getId(),
                message.getRoom().getId(),
                new UserSummary(message.getSender().getId(), message.getSender().getUsername()),
                message.getContent(),
                message.getCreatedAt(),
                message.getType(),
                attachment);
    }
}
