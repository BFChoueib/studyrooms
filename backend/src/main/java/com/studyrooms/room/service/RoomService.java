package com.studyrooms.room.service;

import com.studyrooms.common.exception.BadRequestException;
import com.studyrooms.common.exception.NotFoundException;
import com.studyrooms.room.dto.CreateRoomRequest;
import com.studyrooms.room.dto.RoomMemberResponse;
import com.studyrooms.room.dto.RoomResponse;
import com.studyrooms.room.entity.Room;
import com.studyrooms.room.entity.RoomMember;
import com.studyrooms.room.repository.RoomMemberRepository;
import com.studyrooms.room.repository.RoomRepository;
import com.studyrooms.user.entity.User;
import com.studyrooms.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Room use cases. Every method resolves the acting user from the JWT username,
 * never from a client-supplied id.
 */
@Service
@RequiredArgsConstructor
public class RoomService {

    private final RoomRepository roomRepository;
    private final RoomMemberRepository roomMemberRepository;
    private final UserRepository userRepository;

    /** Creates the room AND makes the creator its first member. */
    @Transactional
    public RoomResponse createRoom(CreateRoomRequest request, String username) {
        User creator = findUser(username);

        Room room = Room.builder()
                .name(request.name().trim())
                .description(trimToNull(request.description()))
                .createdBy(creator)
                .build();
        room = roomRepository.saveAndFlush(room);

        roomMemberRepository.saveAndFlush(RoomMember.builder()
                .room(room)
                .user(creator)
                .build());

        return toResponse(room, 1L, true);
    }

    /** All rooms, newest first, with membership info for the caller. */
    @Transactional(readOnly = true)
    public List<RoomResponse> listRooms(String username) {
        User user = findUser(username);
        List<Room> rooms = roomRepository.findAllByOrderByCreatedAtDesc();

        Set<Long> joinedRoomIds = new HashSet<>(roomMemberRepository.findRoomIdsByUserId(user.getId()));
        List<Long> roomIds = rooms.stream().map(Room::getId).toList();
        Map<Long, Long> counts = memberCounts(roomIds);

        return rooms.stream()
                .map(room -> toResponse(room, counts.getOrDefault(room.getId(), 0L),
                        joinedRoomIds.contains(room.getId())))
                .toList();
    }

    /** Only the rooms the caller has joined. */
    @Transactional(readOnly = true)
    public List<RoomResponse> listMyRooms(String username) {
        User user = findUser(username);
        List<RoomMember> memberships = roomMemberRepository.findMembershipsWithRoom(user.getId());

        List<Long> roomIds = memberships.stream().map(m -> m.getRoom().getId()).toList();
        Map<Long, Long> counts = memberCounts(roomIds);

        return memberships.stream()
                .map(m -> toResponse(m.getRoom(), counts.getOrDefault(m.getRoom().getId(), 0L), true))
                .toList();
    }

    @Transactional(readOnly = true)
    public RoomResponse getRoom(Long roomId, String username) {
        Room room = findRoom(roomId);
        User user = findUser(username);
        long count = roomMemberRepository.countByRoom_Id(roomId);
        boolean joined = roomMemberRepository.existsByRoom_IdAndUser_Id(roomId, user.getId());
        return toResponse(room, count, joined);
    }

    /** Idempotent: joining twice is fine and returns the room. */
    @Transactional
    public RoomResponse joinRoom(Long roomId, String username) {
        Room room = findRoom(roomId);
        User user = findUser(username);

        // INSERT ... ON CONFLICT DO NOTHING: safe under concurrent requests.
        roomMemberRepository.insertIfAbsent(roomId, user.getId());

        long count = roomMemberRepository.countByRoom_Id(roomId);
        return toResponse(room, count, true);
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

    // ---------- helpers ----------

    private Map<Long, Long> memberCounts(List<Long> roomIds) {
        if (roomIds.isEmpty()) {
            return Map.of();
        }
        return roomMemberRepository.countMembersByRoomIds(roomIds).stream()
                .collect(Collectors.toMap(
                        RoomMemberRepository.RoomMemberCount::getRoomId,
                        RoomMemberRepository.RoomMemberCount::getMemberCount));
    }

    private RoomResponse toResponse(Room room, long memberCount, boolean joined) {
        return new RoomResponse(
                room.getId(),
                room.getName(),
                room.getDescription(),
                com.studyrooms.user.dto.UserSummary.from(room.getCreatedBy()),
                room.getCreatedAt(),
                memberCount,
                joined);
    }

    private Room findRoom(Long roomId) {
        return roomRepository.findById(roomId)
                .orElseThrow(() -> new NotFoundException("Room not found: " + roomId));
    }

    private User findUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new NotFoundException("User not found: " + username));
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
