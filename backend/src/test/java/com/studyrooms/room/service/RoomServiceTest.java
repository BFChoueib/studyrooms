package com.studyrooms.room.service;

import com.studyrooms.common.exception.BadRequestException;
import com.studyrooms.common.exception.NotFoundException;
import com.studyrooms.message.repository.MessageRepository;
import com.studyrooms.room.dto.CreateRoomRequest;
import com.studyrooms.room.dto.RoomResponse;
import com.studyrooms.room.entity.Room;
import com.studyrooms.room.entity.RoomMember;
import com.studyrooms.room.entity.RoomType;
import com.studyrooms.room.repository.RoomMemberRepository;
import com.studyrooms.room.repository.RoomReadStateRepository;
import com.studyrooms.room.repository.RoomRepository;
import com.studyrooms.user.entity.User;
import com.studyrooms.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RoomServiceTest {

    @Mock
    private RoomRepository roomRepository;

    @Mock
    private RoomMemberRepository roomMemberRepository;

    @Mock
    private RoomReadStateRepository roomReadStateRepository;

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private RoomService roomService;

    private final User user = User.builder()
            .id(1L)
            .username("sara")
            .email("sara@example.com")
            .passwordHash("$2a$10$hash")
            .build();

    private Room roomWithId(Long id) {
        return Room.builder()
                .id(id)
                .name("Machine Learning")
                .description("ML study group")
                .createdBy(user)
                .createdAt(Instant.parse("2026-01-01T10:00:00Z"))
                .build();
    }

    @Test
    void createRoomAlsoAddsTheCreatorAsMember() {
        when(userRepository.findByUsername("sara")).thenReturn(Optional.of(user));
        when(roomRepository.saveAndFlush(any(Room.class))).thenAnswer(invocation -> {
            Room unsaved = invocation.getArgument(0);
            return Room.builder()
                    .id(10L)
                    .name(unsaved.getName())
                    .description(unsaved.getDescription())
                    .createdBy(unsaved.getCreatedBy())
                    .createdAt(Instant.now())
                    .build();
        });
        when(roomMemberRepository.saveAndFlush(any(RoomMember.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        RoomResponse response = roomService.createRoom(
                new CreateRoomRequest("  Machine Learning  ", "  ML study group  "), "sara");

        assertEquals(10L, response.id());
        assertEquals("Machine Learning", response.name());
        assertEquals("ML study group", response.description());
        assertEquals("sara", response.createdBy().username());
        assertEquals(1L, response.memberCount());
        assertTrue(response.joined());

        verify(roomMemberRepository).saveAndFlush(any(RoomMember.class));
    }

    @Test
    void joiningTwiceIsIdempotentAtTheServiceLevel() {
        when(roomRepository.findById(5L)).thenReturn(Optional.of(roomWithId(5L)));
        when(userRepository.findByUsername("sara")).thenReturn(Optional.of(user));
        when(roomMemberRepository.countByRoom_Id(5L)).thenReturn(2L);

        RoomResponse response = roomService.joinRoom(5L, "sara");

        // The insert uses ON CONFLICT DO NOTHING, so no duplicate or exception.
        verify(roomMemberRepository).insertIfAbsent(5L, 1L);
        assertEquals(2L, response.memberCount());
        assertTrue(response.joined());
    }

    @Test
    void leavingARoomYouDidNotJoinFails() {
        when(roomRepository.findById(5L)).thenReturn(Optional.of(roomWithId(5L)));
        when(userRepository.findByUsername("sara")).thenReturn(Optional.of(user));
        when(roomMemberRepository.findByRoom_IdAndUser_Id(5L, 1L)).thenReturn(Optional.empty());

        assertThrows(BadRequestException.class, () -> roomService.leaveRoom(5L, "sara"));
        verify(roomMemberRepository, never()).delete(any());
    }

    @Test
    void missingRoomThrowsNotFound() {
        when(roomRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> roomService.getRoom(99L, "sara"));
    }

    @Test
    void listRoomsIncludesTheCallersUnreadCount() {
        MessageRepository.RoomUnreadCount unread = new MessageRepository.RoomUnreadCount() {
            @Override
            public Long getRoomId() {
                return 5L;
            }

            @Override
            public Long getUnreadCount() {
                return 3L;
            }
        };

        when(userRepository.findByUsername("sara")).thenReturn(Optional.of(user));
        when(roomRepository.findAllByTypeOrderByCreatedAtDesc(RoomType.PUBLIC))
                .thenReturn(List.of(roomWithId(5L)));
        when(roomMemberRepository.findRoomIdsByUserId(1L)).thenReturn(List.of(5L));
        when(messageRepository.countUnreadByRoomIds(anyCollection(), eq(1L)))
                .thenReturn(List.of(unread));

        RoomResponse response = roomService.listRooms("sara").get(0);

        assertEquals(3L, response.unreadCount());
        assertTrue(response.joined());
        assertEquals(RoomType.PUBLIC, response.type());
    }

    @Test
    void newMemberStartsWithAZeroUnreadCursor() {
        when(roomRepository.findById(5L)).thenReturn(Optional.of(roomWithId(5L)));
        when(userRepository.findByUsername("sara")).thenReturn(Optional.of(user));
        when(roomMemberRepository.insertIfAbsent(5L, 1L)).thenReturn(1);
        when(messageRepository.findMaxIdByRoomId(5L)).thenReturn(50L);
        when(roomMemberRepository.countByRoom_Id(5L)).thenReturn(1L);

        RoomResponse response = roomService.joinRoom(5L, "sara");

        verify(roomReadStateRepository).markRead(5L, 1L, 50L);
        assertEquals(0L, response.unreadCount());
    }

    @Test
    void directMessageCreatesOnePrivateRoomWithBothMembers() {
        User omar = User.builder()
                .id(2L)
                .username("omar")
                .email("omar@example.com")
                .passwordHash("$2a$10$hash")
                .build();

        when(userRepository.findByUsername("sara")).thenReturn(Optional.of(user));
        when(userRepository.findByUsername("omar")).thenReturn(Optional.of(omar));
        when(roomRepository.findByDirectKey("1:2")).thenReturn(Optional.empty());
        when(roomRepository.saveAndFlush(any(Room.class))).thenAnswer(invocation -> {
            Room unsaved = invocation.getArgument(0);
            return Room.builder()
                    .id(20L)
                    .name(unsaved.getName())
                    .description(unsaved.getDescription())
                    .createdBy(unsaved.getCreatedBy())
                    .type(unsaved.getType())
                    .directKey(unsaved.getDirectKey())
                    .createdAt(Instant.now())
                    .build();
        });
        when(roomMemberRepository.saveAndFlush(any(RoomMember.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        RoomResponse response = roomService.startDirectRoom("sara", "omar");

        assertEquals(RoomType.DIRECT, response.type());
        assertEquals("sara & omar", response.name());
        assertEquals(2L, response.memberCount());
        assertTrue(response.joined());
        verify(roomMemberRepository, times(2)).saveAndFlush(any(RoomMember.class));
    }

    @Test
    void cannotStartADirectMessageWithYourself() {
        when(userRepository.findByUsername("sara")).thenReturn(Optional.of(user));

        assertThrows(BadRequestException.class, () -> roomService.startDirectRoom("sara", "SARA"));
        verify(roomRepository, never()).saveAndFlush(any());
    }
}
