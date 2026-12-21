package com.rentora.inspection;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/**
 * A photo attached to an inspection item. {@code sha256} is computed by the server over the exact stored
 * bytes, and {@code receivedAt} is the server's clock, not the phone's: neither can be supplied by a client.
 */
@Entity
@Table(name = "inspection_photos")
public class InspectionPhoto implements Persistable<UUID> {

    /** The ID is assigned by us, so tell Spring Data whether this is an insert (avoids a merge). */
    @Transient
    private boolean isNew = true;

    /** Assigned before upload so the storage key can include it. */
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "inspection_item_id", nullable = false)
    private InspectionItem item;

    @Column(name = "uploaded_by", nullable = false)
    private UUID uploadedBy;

    @Column(name = "storage_key", nullable = false, unique = true, length = 300)
    private String storageKey;

    @Column(name = "content_type", nullable = false, length = 50)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(nullable = false, length = 64)
    private String sha256;

    private Integer width;

    private Integer height;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PhotoPurpose purpose;

    protected InspectionPhoto() {
        // for JPA
    }

    InspectionPhoto(UUID id, InspectionItem item, UUID uploadedBy, String storageKey, String contentType,
            long sizeBytes, String sha256, Integer width, Integer height, Instant receivedAt, PhotoPurpose purpose) {
        this.id = id;
        this.item = item;
        this.uploadedBy = uploadedBy;
        this.storageKey = storageKey;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.sha256 = sha256;
        this.width = width;
        this.height = height;
        this.receivedAt = receivedAt;
        this.purpose = purpose;
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }

    public InspectionItem getItem() {
        return item;
    }

    public UUID getUploadedBy() {
        return uploadedBy;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getContentType() {
        return contentType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public String getSha256() {
        return sha256;
    }

    public Integer getWidth() {
        return width;
    }

    public Integer getHeight() {
        return height;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public PhotoPurpose getPurpose() {
        return purpose;
    }
}
