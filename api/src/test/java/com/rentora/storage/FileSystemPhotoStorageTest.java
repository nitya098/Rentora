package com.rentora.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStream;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileSystemPhotoStorageTest {

    @TempDir
    Path root;

    @Test
    void storesReadsAndDeletes() throws Exception {
        PhotoStorage storage = new FileSystemPhotoStorage(root);
        storage.put("inspections/a/b.jpg", new byte[] {1, 2, 3}, "image/jpeg");
        try (InputStream in = storage.open("inspections/a/b.jpg")) {
            assertThat(in.readAllBytes()).containsExactly(1, 2, 3);
        }
        storage.delete("inspections/a/b.jpg");
        assertThatThrownBy(() -> storage.open("inspections/a/b.jpg"))
                .isInstanceOf(PhotoStorage.StoredObjectNotFoundException.class);
    }

    @Test
    void neverOverwritesEvidence() {
        PhotoStorage storage = new FileSystemPhotoStorage(root);
        storage.put("x.jpg", new byte[] {1}, "image/jpeg");
        assertThatThrownBy(() -> storage.put("x.jpg", new byte[] {2}, "image/jpeg")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsKeysThatEscapeTheRoot() {
        PhotoStorage storage = new FileSystemPhotoStorage(root);
        assertThatThrownBy(() -> storage.put("../outside.jpg", new byte[] {1}, "image/jpeg"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
