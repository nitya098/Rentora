package com.rentora.storage;

import java.util.Optional;
import java.util.UUID;

/**
 * Finds the stored-photo record behind a signed link. Each feature that keeps photos (inspections,
 * repairs) provides one, so a single signed-link endpoint can serve them all.
 */
public interface PhotoRecords {

    Optional<PhotoRecord> find(UUID photoId);

    record PhotoRecord(String storageKey, String contentType, long sizeBytes, String sha256) {}
}
