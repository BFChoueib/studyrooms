package com.studyrooms.file;

import com.studyrooms.common.exception.BadRequestException;
import com.studyrooms.common.exception.NotFoundException;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.UUID;

/**
 * Disk storage for shared files.
 *
 * Security choices:
 * - Only PDF/PNG/JPEG are accepted.
 * - The file on disk gets a random UUID name, so user input never becomes a path.
 * - Paths are normalized and must stay inside the upload directory (no traversal).
 * - Maximum size is 5 MB, enforced both by Spring multipart config and here.
 */
@Service
public class FileStorageService {

    public static final long MAX_FILE_SIZE = 5L * 1024 * 1024;

    /** Declared content type -> canonical extension. */
    private static final Map<String, String> ALLOWED_TYPES = Map.of(
            "application/pdf", "pdf",
            "image/png", "png",
            "image/jpeg", "jpg"
    );

    private final Path root;

    public FileStorageService(@Value("${app.storage.upload-dir}") String uploadDir) {
        this.root = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    @PostConstruct
    void init() {
        try {
            Files.createDirectories(root);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not create upload directory: " + root, ex);
        }
    }

    public StoredFile store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("A file is required");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BadRequestException("File must be 5 MB or smaller");
        }

        String contentType = normalizeContentType(file.getContentType());
        String extension = ALLOWED_TYPES.get(contentType);
        if (extension == null) {
            throw new BadRequestException("Only PDF, PNG and JPG files are allowed");
        }

        String originalName = sanitizeName(file.getOriginalFilename(), extension);
        String storedName = UUID.randomUUID() + "." + extension;
        Path target = root.resolve(storedName).normalize();

        if (!target.startsWith(root)) {
            throw new BadRequestException("Invalid file path");
        }

        try (InputStream input = file.getInputStream()) {
            Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not store the uploaded file", ex);
        }

        return new StoredFile(originalName, storedName, file.getSize(), contentType);
    }

    /** Loads a file for download; storedName always comes from our own database. */
    public Resource load(String storedName) {
        Path file = root.resolve(storedName).normalize();
        if (!file.startsWith(root) || !Files.isRegularFile(file)) {
            throw new NotFoundException("File not found");
        }
        try {
            return new UrlResource(file.toUri());
        } catch (MalformedURLException ex) {
            throw new NotFoundException("File not found");
        }
    }

    public void delete(String storedName) {
        try {
            Files.deleteIfExists(root.resolve(storedName).normalize());
        } catch (IOException ignored) {
            // Best effort: a leftover file is preferable to masking the original error.
        }
    }

    private String normalizeContentType(String contentType) {
        if (contentType == null) {
            return "";
        }
        // Some browsers still send the non-standard image/jpg.
        if (contentType.equalsIgnoreCase("image/jpg")) {
            return "image/jpeg";
        }
        return contentType.toLowerCase();
    }

    private String sanitizeName(String originalName, String extension) {
        String fallback = "attachment." + extension;
        if (originalName == null || originalName.isBlank()) {
            return fallback;
        }

        // Remove directory parts and characters that break Content-Disposition.
        String clean = StringUtils.cleanPath(originalName).replace('\\', '/');
        clean = clean.substring(clean.lastIndexOf('/') + 1)
                .replaceAll("[\\r\\n\\t\"]", "_")
                .trim();

        if (clean.isBlank() || clean.equals(".") || clean.equals("..")) {
            return fallback;
        }
        return clean.length() > 200 ? clean.substring(clean.length() - 200) : clean;
    }
}
