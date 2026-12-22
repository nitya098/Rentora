package com.rentora.storage;

import com.rentora.common.web.ApiException;
import com.rentora.storage.ImageInspector.ImageInfo;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/**
 * The shared part of every photo upload: size limit, content check by magic bytes, SHA-256 fingerprint,
 * and storing the bytes so that a rolled-back database write never leaves an orphaned file.
 */
@Component
public class PhotoUploads {

    private static final Logger log = LoggerFactory.getLogger(PhotoUploads.class);
    public static final long MAX_BYTES = 10L * 1024 * 1024;

    private final PhotoStorage storage;

    public PhotoUploads(PhotoStorage storage) {
        this.storage = storage;
    }

    /** A stored photo, ready to be recorded in the database under {@code id}. */
    public record Stored(UUID id, String key, String contentType, long sizeBytes, String sha256, Integer width,
            Integer height) {}

    /**
     * Validates and stores an upload under {@code keyPrefix/<id>.<ext>}. Must run inside a transaction: if it
     * rolls back, the stored file is deleted again.
     */
    public Stored store(String keyPrefix, MultipartFile file) {
        byte[] bytes = read(file);
        ImageInfo uploaded = ImageInspector.inspect(bytes)
                .orElseThrow(() -> new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported file",
                        "Upload a JPEG, PNG or WebP photo."));
        // Location, device and time metadata never reach storage; the fingerprint is of what's stored.
        bytes = ImageMetadata.strip(bytes, uploaded.contentType());
        ImageInfo info = ImageInspector.inspect(bytes).orElse(uploaded);
        UUID id = UUID.randomUUID();
        String key = "%s/%s.%s".formatted(keyPrefix, id, info.extension());
        storage.put(key, bytes, info.contentType());
        deleteIfRolledBack(key);
        return new Stored(id, key, info.contentType(), bytes.length, sha256(bytes), info.width(), info.height());
    }

    private void deleteIfRolledBack(String key) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    try {
                        storage.delete(key);
                    } catch (RuntimeException e) {
                        log.warn("Could not clean up orphaned photo {}", key, e);
                    }
                }
            }
        });
    }

    private static byte[] read(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "No file", "Choose a photo to upload.");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ApiException(HttpStatus.CONTENT_TOO_LARGE, "Photo too large", "Photos can be at most 10 MB.");
        }
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
