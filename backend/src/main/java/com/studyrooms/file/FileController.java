package com.studyrooms.file;

import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

@RestController
@RequiredArgsConstructor
public class FileController {

    private final FileService fileService;

    /**
     * Authenticated download. The frontend fetches this with the JWT and saves
     * the returned blob, because a plain <a href> cannot send an Authorization header.
     */
    @GetMapping("/api/rooms/{roomId}/files/{messageId}")
    public ResponseEntity<Resource> download(@PathVariable Long roomId,
                                             @PathVariable Long messageId,
                                             Authentication authentication) {
        FileService.Download download = fileService.loadForUser(roomId, messageId, authentication.getName());

        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(download.fileName(), StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(download.contentType()))
                .contentLength(download.size())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(download.resource());
    }
}
