package com.studyrooms.message.dto;

/**
 * Metadata for a file attached to a message. downloadUrl is an authenticated
 * REST endpoint; the frontend fetches it with the JWT and saves the blob.
 */
public record FileAttachment(
        String name,
        long size,
        String contentType,
        String downloadUrl
) {
}
