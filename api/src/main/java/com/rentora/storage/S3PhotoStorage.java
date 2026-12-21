package com.rentora.storage;

import java.io.InputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/** Keeps photos in an S3-compatible bucket (Cloudflare R2, MinIO, AWS S3). The bucket must be private. */
public class S3PhotoStorage implements PhotoStorage {

    private final S3Client client;
    private final String bucket;

    public S3PhotoStorage(S3Client client, String bucket) {
        this.client = client;
        this.bucket = bucket;
    }

    @Override
    public void put(String key, byte[] bytes, String contentType) {
        client.putObject(
                PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(key)
                        .contentType(contentType)
                        // Conditional write: fails instead of replacing an existing object.
                        .ifNoneMatch("*")
                        .build(),
                RequestBody.fromBytes(bytes));
    }

    @Override
    public InputStream open(String key) {
        try {
            return client.getObject(GetObjectRequest.builder().bucket(bucket).key(key).build());
        } catch (NoSuchKeyException e) {
            throw new StoredObjectNotFoundException(key);
        }
    }

    @Override
    public void delete(String key) {
        client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
    }
}
