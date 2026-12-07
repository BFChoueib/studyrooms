package com.studyrooms.message.service;

import com.studyrooms.file.FileStorageService;
import com.studyrooms.message.dto.ChatMessageResponse;
import com.studyrooms.message.entity.Message;
import com.studyrooms.message.event.MessageCreatedEvent;
import com.studyrooms.message.repository.MessageRepository;
import com.studyrooms.room.entity.Room;
import com.studyrooms.room.repository.RoomMemberRepository;
import com.studyrooms.room.repository.RoomRepository;
import com.studyrooms.security.AuthenticatedUser;
import com.studyrooms.user.entity.User;
import com.studyrooms.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatMessageServiceTest {

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private RoomRepository roomRepository;

    @Mock
    private RoomMemberRepository roomMemberRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private FileStorageService fileStorageService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private ChatMessageService chatMessageService;

    private final User sender = User.builder()
            .id(1L)
            .username("sara")
            .email("sara@example.com")
            .passwordHash("$2a$10$hash")
            .build();

    private final Room room = Room.builder()
            .id(5L)
            .name("Machine Learning")
            .createdBy(sender)
            .createdAt(Instant.now())
            .build();

    @Test
    void nonMembersCannotSendMessages() {
        when(roomMemberRepository.existsByRoom_IdAndUser_Id(5L, 1L)).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> chatMessageService.sendMessage(
                5L, new AuthenticatedUser(1L, "sara"), "hello"));

        verify(messageRepository, never()).saveAndFlush(any());
    }

    @Test
    void textMessageIsSavedTrimmedAndBroadcast() {
        when(roomMemberRepository.existsByRoom_IdAndUser_Id(5L, 1L)).thenReturn(true);
        when(roomRepository.getReferenceById(5L)).thenReturn(room);
        when(userRepository.getReferenceById(1L)).thenReturn(sender);
        when(messageRepository.saveAndFlush(any(Message.class))).thenAnswer(invocation -> {
            Message unsaved = invocation.getArgument(0);
            return Message.builder()
                    .id(99L)
                    .room(unsaved.getRoom())
                    .sender(unsaved.getSender())
                    .content(unsaved.getContent())
                    .type(unsaved.getType())
                    .createdAt(Instant.now())
                    .build();
        });

        ChatMessageResponse response = chatMessageService.sendMessage(
                5L, new AuthenticatedUser(1L, "sara"), "  hello room  ");

        assertEquals(99L, response.id());
        assertEquals("hello room", response.content());
        assertEquals("sara", response.sender().username());
        assertNotNull(response.createdAt());
        assertEquals("TEXT", response.type().name());
        verify(eventPublisher).publishEvent(any(MessageCreatedEvent.class));
    }
}
