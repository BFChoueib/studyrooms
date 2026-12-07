package com.studyrooms.room.controller;

import com.studyrooms.room.dto.RoomResponse;
import com.studyrooms.room.service.RoomService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Direct messages are implemented as private two-member rooms, so they reuse
 * history, typing, presence and file sharing with the same membership checks.
 */
@RestController
@RequestMapping("/api/dm")
@RequiredArgsConstructor
public class DirectMessageController {

    private final RoomService roomService;

    @GetMapping
    public List<RoomResponse> list(Authentication authentication) {
        return roomService.listDirectRooms(authentication.getName());
    }

    /** Idempotently opens the conversation with the given username. */
    @PostMapping("/{username}")
    public RoomResponse start(@PathVariable String username, Authentication authentication) {
        return roomService.startDirectRoom(authentication.getName(), username);
    }
}
