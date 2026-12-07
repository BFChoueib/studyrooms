package com.studyrooms.message.controller;

import com.studyrooms.message.dto.ChatMessageResponse;
import com.studyrooms.message.service.ChatMessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * File messages are uploaded over REST (multipart), then broadcast on the room's
 * WebSocket topic like any other message. Binary data never travels through STOMP.
 */
@RestController
@RequestMapping("/api/rooms/{roomId}/files")
@RequiredArgsConstructor
public class RoomFileController {

    private final ChatMessageService chatMessageService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ChatMessageResponse upload(@PathVariable Long roomId,
                                      @RequestPart("file") MultipartFile file,
                                      @RequestParam(required = false) String caption,
                                      Authentication authentication) {
        return chatMessageService.sendFileMessage(roomId, authentication.getName(), file, caption);
    }
}
