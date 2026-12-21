package com.rentora.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStream;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import software.amazon.awssdk.services.s3.S3Client;

/**
 * Runs against a real S3-compatible server when RENTORA_TEST_S3_ENDPOINT is set (CI starts one; locally
 * any S3 emulator works). Skipped otherwise.
 */
@EnabledIfEnvironmentVariable(named = "RENTORA_TEST_S3_ENDPOINT", matches = ".+")
class S3PhotoStorageTest {

    @Test
    void storesReadsAndDeletesAndRefusesOverwrite() throws Exception {
        StorageProperties.S3 config = new StorageProperties.S3(
                System.getenv("RENTORA_TEST_S3_ENDPOINT"), "us-east-1", "rentora-test", "test", "test");
        S3Client client = StorageConfig.s3Client(config);
        try {
            client.createBucket(b -> b.bucket("rentora-test"));
        } catch (RuntimeException alreadyExists) {
            // fine
        }
        PhotoStorage storage = new S3PhotoStorage(client, "rentora-test");
        String key = "inspections/" + UUID.randomUUID() + ".jpg";

        storage.put(key, new byte[] {7, 8, 9}, "image/jpeg");
        try (InputStream in = storage.open(key)) {
            assertThat(in.readAllBytes()).containsExactly(7, 8, 9);
        }
        assertThatThrownBy(() -> storage.put(key, new byte[] {1}, "image/jpeg")).isInstanceOf(RuntimeException.class);

        storage.delete(key);
        assertThatThrownBy(() -> storage.open(key)).isInstanceOf(PhotoStorage.StoredObjectNotFoundException.class);
    }
}
