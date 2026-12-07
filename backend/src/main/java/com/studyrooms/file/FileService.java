package com.studyrooms.file;

import com.studyrooms.common.exception.NotFoundException;
import com.studyrooms.message.entity.Message;
import com.studyrooms.message.entity.MessageType;
import com.studyrooms.message.repository.MessageRepository;
import com.studyrooms.room.repository.RoomMemberRepository;
import com.studyrooms.user.entity.User;
import com.studyrooms.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Permission checks for downloads. Files are only served to room members,
 * and a file can only be downloaded through its own room's URL.
 */
@Service
@RequiredArgsConstructor
public class FileService {

    private final MessageRepository messageRepository;
    private final RoomMemberRepository roomMemberRepository;
    private final UserRepository userRepository;
    private final FileStorageService storageService;

    @Transactional(readOnly = true)
    public Download loadForUser(Long roomId, Long messageId, String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new NotFoundException("User not found"));

        if (!roomMemberRepository.existsByRoom_IdAndUser_Id(roomId, user.getId())) {
            throw new AccessDeniedException("Join the room before downloading its files");
        }

        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new NotFoundException("File not found"));

        boolean belongsToRoom = message.getRoom().getId().equals(roomId);
        if (!belongsToRoom || message.getType() != MessageType.FILE || message.getFileStoredName() == null) {
            throw new NotFoundException("File not found");
        }

        Resource resource = storageService.load(message.getFileStoredName());
        return new Download(
                resource,
                message.getFileName(),
                message.getFileContentType(),
                message.getFileSize() == null ? 0 : message.getFileSize());
    }

    public record Download(Resource resource, String fileName, String contentType, long size) {
    }
}
