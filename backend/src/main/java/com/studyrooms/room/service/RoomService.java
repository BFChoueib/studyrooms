package com.studyrooms.room.service;

import com.studyrooms.common.exception.BadRequestException;
import com.studyrooms.common.exception.NotFoundException;
import com.studyrooms.message.repository.MessageRepository;
import com.studyrooms.room.dto.CreateRoomRequest;
import com.studyrooms.room.dto.RoomMemberResponse;
import com.studyrooms.room.dto.RoomResponse;
import com.studyrooms.room.entity.Room;
import com.studyrooms.room.entity.RoomMember;
import com.studyrooms.room.entity.RoomType;
import com.studyrooms.room.repository.RoomMemberRepository;
import com.studyrooms.room.repository.RoomReadStateRepository;
import com.studyrooms.room.repository.RoomRepository;
import com.studyrooms.user.dto.UserSummary;
import com.studyrooms.user.entity.User;
import com.studyrooms.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Room use cases, including private 1:1 rooms (direct messages) and unread counts.
 * Every method resolves the acting user from the JWT username, never from a
 * client-supplied id.
 */
@Service
@RequiredArgsConstructor
public class RoomService {

    private final RoomRepository roomRepository;
    private final RoomMemberRepository roomMemberRepository;
    private final RoomReadStateRepository roomReadStateRepository;
    private final MessageRepository messageRepository;
    private final UserRepository userRepository;

    /** Creates the room AND makes the creator its first member. */
    @Transactional
    public RoomResponse createRoom(CreateRoomRequest request, String username) {
        User creator = findUser(username);

        Room room = Room.builder()
                .name(request.name().trim())
                .description(trimToNull(request.description()))
                .createdBy(creator)
                .type(RoomType.PUBLIC)
                .build();
        room = roomRepository.saveAndFlush(room);

        roomMemberRepository.saveAndFlush(RoomMember.builder()
                .room(room)
                .user(creator)
                .build());

        return toResponse(room, 1L, true, 0L);
    }

    /** All public rooms, newest first, with membership + unread info for the caller. */
    @Transactional(readOnly = true)
    public List<RoomResponse> listRooms(String username) {
        User user = findUser(username);
        List<Room> rooms = roomRepository.findAllByTypeOrderByCreatedAtDesc(RoomType.PUBLIC);

        Set<Long> joinedRoomIds = new HashSet<>(roomMemberRepository.findRoomIdsByUserId(user.getId()));
        List<Long> roomIds = rooms.stream().map(Room::getId).toList();
        Map<Long, Long> counts = memberCounts(roomIds);
        Map<Long, Long> unread = unreadCounts(new ArrayList<>(joinedRoomIds), user.getId());

        return rooms.stream()
                .map(room -> toResponse(
                        room,
                        counts.getOrDefault(room.getId(), 0L),
                        joinedRoomIds.contains(room.getId()),
                        unread.getOrDefault(room.getId(), 0L)))
                .toList();
    }

    /** Only public rooms the caller has joined. */
    @Transactional(readOnly = true)
    public List<RoomResponse> listMyRooms(String username) {
        User user = findUser(username);
        List<RoomMember> memberships = roomMemberRepository.findMembershipsWithRoom(user.getId()).stream()
                .filter(member -> member.getRoom().getType() == RoomType.PUBLIC)
                .toList();

        List<Long> roomIds = memberships.stream().map(m -> m.getRoom().getId()).toList();
        Map<Long, Long> counts = memberCounts(roomIds);
        Map<Long, Long> unread = unreadCounts(roomIds, user.getId());

        return memberships.stream()
                .map(m -> toResponse(
                        m.getRoom(),
                        counts.getOrDefault(m.getRoom().getId(), 0L),
                        true,
                        unread.getOrDefault(m.getRoom().getId(), 0L)))
                .toList();
    }

    /** Direct 1:1 conversations of the caller. */
    @Transactional(readOnly = true)
    public List<RoomResponse> listDirectRooms(String username) {
        User user = findUser(username);
        List<RoomMember> memberships = roomMemberRepository.findMembershipsWithRoom(user.getId()).stream()
                .filter(member -> member.getRoom().getType() == RoomType.DIRECT)
                .toList();

        List<Long> roomIds = memberships.stream().map(m -> m.getRoom().getId()).toList();
        Map<Long, Long> counts = memberCounts(roomIds);
        Map<Long, Long> unread = unreadCounts(roomIds, user.getId());

        return memberships.stream()
                .map(m -> toResponse(
                        m.getRoom(),
                        counts.getOrDefault(m.getRoom().getId(), 0L),
                        true,
                        unread.getOrDefault(m.getRoom().getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public RoomResponse getRoom(Long roomId, String username) {
        Room room = findRoom(roomId);
        User user = findUser(username);
        long count = roomMemberRepository.countByRoom_Id(roomId);
        boolean joined = roomMemberRepository.existsByRoom_IdAndUser_Id(roomId, user.getId());
        long unread = joined
                ? unreadCounts(List.of(roomId), user.getId()).getOrDefault(roomId, 0L)
                : 0L;
        return toResponse(room, count, joined, unread);
    }

    /** Idempotent: joining twice is fine and never resets an existing unread cursor. */
    @Transactional
    public RoomResponse joinRoom(Long roomId, String username) {
        Room room = findRoom(roomId);
        User user = findUser(username);

        // INSERT ... ON CONFLICT DO NOTHING: safe under concurrent requests.
        int inserted = roomMemberRepository.insertIfAbsent(roomId, user.getId());

        long unread;
        if (inserted > 0) {
            // New members start at zero unread instead of inheriting all history.
            markReadLatest(roomId, user.getId());
            unread = 0;
        } else {
            unread = unreadCounts(List.of(roomId), user.getId()).getOrDefault(roomId, 0L);
        }

        long count = roomMemberRepository.countByRoom_Id(roomId);
        return toResponse(room, count, true, unread);
    }

    @Transactional
    public void leaveRoom(Long roomId, String username) {
        findRoom(roomId);
        User user = findUser(username);

        RoomMember membership = roomMemberRepository.findByRoom_IdAndUser_Id(roomId, user.getId())
                .orElseThrow(() -> new BadRequestException("You are not a member of this room"));
        roomMemberRepository.delete(membership);
    }

    @Transactional(readOnly = true)
    public List<RoomMemberResponse> listMembers(Long roomId) {
        findRoom(roomId); // 404 if the room does not exist
        return roomMemberRepository.findMembersWithUser(roomId).stream()
                .map(rm -> new RoomMemberResponse(
                        rm.getUser().getId(),
                        rm.getUser().getUsername(),
                        rm.getJoinedAt()))
                .toList();
    }

    /**
     * Finds or creates the 1:1 room between two users.
     * The direct_key "minId:maxId" guarantees one room per pair.
     */
    @Transactional
    public RoomResponse startDirectRoom(String currentUsername, String otherUsername) {
        User me = findUser(currentUsername);
        User other = findUser(otherUsername);

        if (me.getId().equals(other.getId())) {
            throw new BadRequestException("You cannot start a conversation with yourself");
        }

        long min = Math.min(me.getId(), other.getId());
        long max = Math.max(me.getId(), other.getId());
        String directKey = min + ":" + max;

        Optional<Room> existing = roomRepository.findByDirectKey(directKey);
        if (existing.isPresent()) {
            Room room = existing.get();
            roomMemberRepository.insertIfAbsent(room.getId(), me.getId());
            roomMemberRepository.insertIfAbsent(room.getId(), other.getId());

            long count = roomMemberRepository.countByRoom_Id(room.getId());
            long unread = unreadCounts(List.of(room.getId()), me.getId())
                    .getOrDefault(room.getId(), 0L);
            return toResponse(room, count, true, unread);
        }

        Room room = Room.builder()
                .name(me.getUsername() + " & " + other.getUsername())
                .description("Direct conversation")
                .createdBy(me)
                .type(RoomType.DIRECT)
                .directKey(directKey)
                .build();
        room = roomRepository.saveAndFlush(room);

        roomMemberRepository.saveAndFlush(RoomMember.builder().room(room).user(me).build());
        roomMemberRepository.saveAndFlush(RoomMember.builder().room(room).user(other).build());

        return toResponse(room, 2L, true, 0L);
    }

    /** Marks the room as read up to its newest message. */
    @Transactional
    public void markRoomRead(Long roomId, String username) {
        findRoom(roomId);
        User user = findUser(username);

        if (!roomMemberRepository.existsByRoom_IdAndUser_Id(roomId, user.getId())) {
            throw new AccessDeniedException("Join the room before marking it as read");
        }
        markReadLatest(roomId, user.getId());
    }

    // ---------- helpers ----------

    private void markReadLatest(Long roomId, Long userId) {
        Long latest = messageRepository.findMaxIdByRoomId(roomId);
        if (latest != null) {
            roomReadStateRepository.markRead(roomId, userId, latest);
        }
    }

    private Map<Long, Long> memberCounts(List<Long> roomIds) {
        if (roomIds.isEmpty()) {
            return Map.of();
        }
        return roomMemberRepository.countMembersByRoomIds(roomIds).stream()
                .collect(Collectors.toMap(
                        RoomMemberRepository.RoomMemberCount::getRoomId,
                        RoomMemberRepository.RoomMemberCount::getMemberCount));
    }

    private Map<Long, Long> unreadCounts(List<Long> roomIds, Long userId) {
        if (roomIds.isEmpty()) {
            return Map.of();
        }
        return messageRepository.countUnreadByRoomIds(roomIds, userId).stream()
                .collect(Collectors.toMap(
                        MessageRepository.RoomUnreadCount::getRoomId,
                        MessageRepository.RoomUnreadCount::getUnreadCount));
    }

    private RoomResponse toResponse(Room room, long memberCount, boolean joined, long unreadCount) {
        return new RoomResponse(
                room.getId(),
                room.getName(),
                room.getDescription(),
                UserSummary.from(room.getCreatedBy()),
                room.getCreatedAt(),
                room.getType(),
                memberCount,
                joined,
                unreadCount);
    }

    private Room findRoom(Long roomId) {
        return roomRepository.findById(roomId)
                .orElseThrow(() -> new NotFoundException("Room not found: " + roomId));
    }

    private User findUser(String username) {
        String normalized = username == null ? null : username.trim().toLowerCase(Locale.ROOT);
        return userRepository.findByUsername(normalized)
                .orElseThrow(() -> new NotFoundException("User not found: " + username));
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
