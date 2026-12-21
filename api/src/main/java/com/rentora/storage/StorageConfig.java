package com.rentora.storage;

import com.rentora.common.security.DevSecrets;
import com.rentora.config.RentoraProperties;
import java.net.URI;
import java.nio.file.Path;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;

@Configuration(proxyBeanMethods = false)
public class StorageConfig {

    @Bean
    PhotoStorage photoStorage(StorageProperties properties, RentoraProperties app) {
        DevSecrets.requireRealSecret("RENTORA_STORAGE_SIGNING_KEY", properties.signingKey(), app.environment());
        return switch (properties.type()) {
            case FILESYSTEM -> new FileSystemPhotoStorage(Path.of(properties.filesystem().root()));
            case S3 -> new S3PhotoStorage(s3Client(properties.s3()), required(properties.s3().bucket(), "bucket"));
        };
    }

    static S3Client s3Client(StorageProperties.S3 s3) {
        S3ClientBuilder builder = S3Client.builder()
                .region(Region.of(StringUtils.hasText(s3.region()) ? s3.region() : "auto"))
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(
                        required(s3.accessKey(), "access-key"), required(s3.secretKey(), "secret-key"))))
                // R2 and MinIO address buckets by path rather than by sub-domain.
                .forcePathStyle(true);
        if (StringUtils.hasText(s3.endpoint())) {
            builder.endpointOverride(URI.create(s3.endpoint()));
        }
        return builder.build();
    }

    private static String required(String value, String name) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalStateException("rentora.storage.s3." + name + " must be set when storage type is s3");
        }
        return value;
    }
}
