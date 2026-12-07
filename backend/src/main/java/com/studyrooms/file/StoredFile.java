package com.studyrooms.file;

/** Metadata returned after a file has been written to disk. */
public record StoredFile(
        String originalName,
        String storedName,
        long size,
        String contentType
) {
}
