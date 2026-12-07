package com.studyrooms.message.controller;

import com.studyrooms.message.dto.MessageHistoryResponse;
import com.studyrooms.message.service.ChatMessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoint for message history. Live messages travel on the WebSocket;
 * this endpoint is used when a room is opened (and when scrolling up for older
 * messages).
 *
 * Examples:
 *   GET /api/rooms/1/messages?size=30
 *   GET /api/rooms/1/messages?size=30&before=120
 */
@RestController
@RequestMapping("/api/rooms/{roomId}/messages")
@RequiredArgsConstructor
public class MessageHistoryController {

    private final ChatMessageService chatMessageService;

    @GetMapping
    public MessageHistoryResponse history(@PathVariable Long roomId,
                                          @RequestParam(defaultValue = "30") int size,
                                          @RequestParam(required = false) Long before,
                                          Authentication authentication) {
        return chatMessageService.getHistory(roomId, before, size, authentication.getName());
    }
}
