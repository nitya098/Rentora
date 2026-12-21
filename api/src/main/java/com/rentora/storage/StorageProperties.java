package com.rentora.storage;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Where photos are kept. {@code filesystem} needs no setup and suits local development; {@code s3} works
 * with any S3-compatible store (Cloudflare R2 in production, MinIO or AWS elsewhere).
 *
 * @param signingKey HMAC key for expiring photo links; at least 32 characters
 * @param linkTtl how long a photo link stays valid
 */
@Validated
@ConfigurationProperties(prefix = "rentora.storage")
public record StorageProperties(
        @NotNull Type type,
        @NotBlank @Size(min = 32) String signingKey,
        @NotNull Duration linkTtl,
        @Valid @NotNull FileSystem filesystem,
        @Valid @NotNull S3 s3) {

    public enum Type {
        FILESYSTEM,
        S3
    }

    public record FileSystem(@NotBlank String root) {}

    /**
     * @param endpoint e.g. {@code https://<account>.r2.cloudflarestorage.com}; empty for AWS itself
     * @param region R2 uses {@code auto}
     */
    public record S3(String endpoint, String region, String bucket, String accessKey, String secretKey) {}
}
