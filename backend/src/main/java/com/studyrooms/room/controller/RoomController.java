package com.studyrooms.room.controller;

import com.studyrooms.room.dto.CreateRoomRequest;
import com.studyrooms.room.dto.RoomMemberResponse;
import com.studyrooms.room.dto.RoomResponse;
import com.studyrooms.room.service.RoomService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * All endpoints require a valid JWT (see SecurityConfig).
 * The acting user always comes from the token, never from the request body.
 */
@RestController
@RequestMapping("/api/rooms")
@RequiredArgsConstructor
public class RoomController {

    private final RoomService roomService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RoomResponse create(@Valid @RequestBody CreateRoomRequest request, Authentication authentication) {
        return roomService.createRoom(request, authentication.getName());
    }

    @GetMapping
    public List<RoomResponse> list(Authentication authentication) {
        return roomService.listRooms(authentication.getName());
    }

    /** Rooms the current user has joined. Declared before /{id} for clarity. */
    @GetMapping("/mine")
    public List<RoomResponse> mine(Authentication authentication) {
        return roomService.listMyRooms(authentication.getName());
    }

    @GetMapping("/{roomId}")
    public RoomResponse get(@PathVariable Long roomId, Authentication authentication) {
        return roomService.getRoom(roomId, authentication.getName());
    }

    @PostMapping("/{roomId}/join")
    public RoomResponse join(@PathVariable Long roomId, Authentication authentication) {
        return roomService.joinRoom(roomId, authentication.getName());
    }

    @DeleteMapping("/{roomId}/leave")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(@PathVariable Long roomId, Authentication authentication) {
        roomService.leaveRoom(roomId, authentication.getName());
    }

    @GetMapping("/{roomId}/members")
    public List<RoomMemberResponse> members(@PathVariable Long roomId) {
        return roomService.listMembers(roomId);
    }

    /** Marks the room as read up to the newest message (used by unread badges). */
    @PostMapping("/{roomId}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@PathVariable Long roomId, Authentication authentication) {
        roomService.markRoomRead(roomId, authentication.getName());
    }
}
